package com.mori.memorymap.feature.friends.tap

import android.app.Activity
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.nfc.NfcAdapter
import android.nfc.cardemulation.CardEmulation
import android.nfc.cardemulation.HostApduService
import android.nfc.tech.IsoDep
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import java.io.Closeable
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlin.coroutines.EmptyCoroutineContext

internal enum class TapRole { Share, Connect }

internal data class TapCapabilities(
    val reader: Boolean,
    val enabled: Boolean,
    val hce: Boolean,
    val unlocked: Boolean,
    val secureNfc: Boolean,
) {
    fun supports(role: TapRole) = reader && enabled && unlocked && (role == TapRole.Connect || hce)
}

internal class MoriTapNfc(private val activity: Activity) {
    private val adapter = NfcAdapter.getDefaultAdapter(activity)

    fun capabilities() = TapCapabilities(
        reader = adapter != null && activity.packageManager.hasSystemFeature(PackageManager.FEATURE_NFC),
        enabled = adapter?.isEnabled == true,
        hce = activity.packageManager.hasSystemFeature(PackageManager.FEATURE_NFC_HOST_CARD_EMULATION),
        unlocked = activity.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == false,
        secureNfc = Build.VERSION.SDK_INT >= 29 && adapter?.isSecureNfcEnabled == true,
    )

    fun share(token: String, deadline: Long, onRead: () -> Unit): Closeable {
        val card = CardEmulation.getInstance(checkNotNull(adapter))
        val service = ComponentName(activity, MoriTapCardService::class.java)
        check(card.setPreferredService(activity, service))
        val offer = ActiveOffer(token, deadline, onRead)
        activeOffer.set(offer)
        return Closeable {
            if (activeOffer.compareAndSet(offer, null)) runCatching { card.unsetPreferredService(activity) }
        }
    }

    /**
     * Touch-to-connect with no roles (owner 2026-12-03): the phone takes turns offering [token] and reading, each turn a
     * random 0.35–1 s so two phones on this screen fall out of step and one reads the other within a touch. A turn never
     * ends mid-exchange. [onFound] gets the other phone's code once.
     */
    fun alternate(token: String, deadline: Long, onFound: (String) -> Unit): Closeable {
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        val random = java.util.Random()
        val stopped = AtomicBoolean(false)
        val exchanging = AtomicBoolean(false)
        var reading = random.nextBoolean()
        var current: Closeable? = null
        val step = object : Runnable {
            override fun run() {
                if (stopped.get()) return
                val busy = exchanging.get() || SystemClock.elapsedRealtime() - lastCardCommand.get() < 300
                if (!busy) {
                    runCatching { current?.close() }
                    current = null
                    reading = !reading
                    current = runCatching {
                        if (reading) connect(true, onReading = {}, onTag = { exchanging.set(true) }) { found, _ ->
                            exchanging.set(false)
                            if (found != null && stopped.compareAndSet(false, true)) handler.post { onFound(found) }
                        } else share(token, deadline) {}
                    }.getOrNull()
                }
                if (!stopped.get()) handler.postDelayed(this, if (busy) 120L else 350L + random.nextInt(650))
            }
        }
        handler.post(step)
        return Closeable {
            stopped.set(true)
            handler.removeCallbacks(step)
            runCatching { current?.close() }
        }
    }

    fun connect(automatic: Boolean, onReading: () -> Unit, onTag: () -> Unit = {}, onResult: (String?, Boolean) -> Unit): Closeable {
        val nfc = checkNotNull(adapter)
        val active = AtomicBoolean(true)
        val attempts = AtomicInteger()
        val connected = AtomicReference<IsoDep?>()
        nfc.enableReaderMode(activity, { tag ->
            val iso = IsoDep.get(tag)
            if (iso != null && active.get() && connected.compareAndSet(null, iso)) {
                onTag()
                if (!automatic) onReading()
                val token = try {
                    iso.connect()
                    iso.timeout = 800
                    if (!active.get() || !MoriTapProtocol.accepted(iso.transceive(MoriTapProtocol.selectAid))) null
                    else MoriTapProtocol.tokenFrom(iso.transceive(MoriTapProtocol.readToken))
                } catch (_: IOException) {
                    null // Includes TagLostException when the phones separate mid-exchange.
                } catch (_: SecurityException) {
                    null // Android may revoke an old tag before it can be connected.
                } finally {
                    runCatching { iso.close() }
                }
                val stop = token != null || (!automatic && attempts.incrementAndGet() >= MAX_ATTEMPTS)
                if (!stop) connected.compareAndSet(iso, null)
                if (active.get() && (!automatic || token != null)) onResult(token, stop)
                else if (automatic) onResult(null, false)
            }
        }, NfcAdapter.FLAG_READER_NFC_A or NfcAdapter.FLAG_READER_SKIP_NDEF_CHECK or
            NfcAdapter.FLAG_READER_NO_PLATFORM_SOUNDS, null)
        return Closeable {
            active.set(false)
            runCatching { nfc.disableReaderMode(activity) }
            connected.getAndSet(null)?.let { iso ->
                Dispatchers.IO.dispatch(EmptyCoroutineContext) { runCatching { iso.close() } }
            }
        }
    }

    private companion object { const val MAX_ATTEMPTS = 3 }
}

private class ActiveOffer(val token: String, val deadline: Long, val onRead: () -> Unit) {
    val reads = AtomicInteger()
}

private val activeOffer = AtomicReference<ActiveOffer?>()

/** When a reader last spoke to this phone's card (elapsed ms): a turn of [MoriTapNfc.alternate] waits for it to finish. */
private val lastCardCommand = java.util.concurrent.atomic.AtomicLong(0L)

/** Android binds this service through its NFC process. It never authenticates or accesses the network. */
class MoriTapCardService : HostApduService() {
    private val card = MoriTapProtocol.Card()
    private var selectedOffer: ActiveOffer? = null

    override fun processCommandApdu(commandApdu: ByteArray?, extras: Bundle?): ByteArray {
        lastCardCommand.set(SystemClock.elapsedRealtime())
        val offer = activeOffer.get()?.takeIf { SystemClock.elapsedRealtime() < it.deadline && it.reads.get() < 3 }
        if (selectedOffer !== offer) {
            card.reset()
            selectedOffer = offer
        }
        return card.answer(commandApdu ?: byteArrayOf(), offer?.token).also { response ->
            if (offer != null && MoriTapProtocol.tokenFrom(response) != null) {
                offer.reads.incrementAndGet()
                offer.onRead()
            }
        }
    }

    override fun onDeactivated(reason: Int) {
        selectedOffer = null
        card.reset()
    }
}
