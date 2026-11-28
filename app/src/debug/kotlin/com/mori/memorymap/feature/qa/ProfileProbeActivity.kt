package com.mori.memorymap.feature.qa

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.mori.memorymap.designsystem.MoriFoundationTheme
import com.mori.memorymap.feature.memory.GeocoderPlaceNameSource
import com.mori.memorymap.feature.profile.AndroidAvatarImages
import com.mori.memorymap.feature.profile.AvatarRoute
import com.mori.memorymap.feature.profile.AvatarViewModel
import com.mori.memorymap.feature.profile.BirthdayRoute
import com.mori.memorymap.feature.profile.BirthdayViewModel
import com.mori.memorymap.feature.profile.ProfileExtrasStore
import java.io.File

/**
 * The avatar and birthday flows over a store in the cache (no account, none of the owner's data), and one lookup of the
 * device's geocoder for public landmarks only. Extra qaScreen: avatar, birthday or place.
 */
class ProfileProbeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val root = File(cacheDir, "shared/profile-test").also { it.deleteRecursively(); it.mkdirs() }
        val store = ProfileExtrasStore(File(root, "profile")).also { it.load() }
        val screen = intent.getStringExtra("qaScreen")
        setContent {
            MoriFoundationTheme {
                when (screen) {
                    "birthday" -> BirthdayRoute(remember { ViewModelProvider(this, viewModelFactory { initializer { BirthdayViewModel(store) } })[BirthdayViewModel::class.java] }, { finish() }, {})
                    "avatar" -> {
                        val vm = remember { ViewModelProvider(this, viewModelFactory { initializer { AvatarViewModel(store, AndroidAvatarImages) } })[AvatarViewModel::class.java] }
                        LaunchedEffect(Unit) {
                            val seed = File(root, "seed.jpg")
                            val bitmap = Bitmap.createBitmap(1200, 800, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(233, 150, 112)) }
                            seed.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                            vm.picked(seed)
                        }
                        AvatarRoute(vm, { finish() }, {})
                    }
                    else -> PlaceProbe()
                }
            }
        }
    }

    /** Public landmarks only: no location of the owner's is read or sent. */
    @androidx.compose.runtime.Composable
    private fun PlaceProbe() {
        var lines by remember { mutableStateOf(listOf("Đang tra cứu")) }
        LaunchedEffect(Unit) {
            val source = GeocoderPlaceNameSource(applicationContext)
            val landmarks = listOf("Bitexco" to (10.7716 to 106.7044), "Ben Thanh" to (10.7721 to 106.6983), "Hoan Kiem" to (21.0287 to 105.8524))
            lines = landmarks.map { (name, at) ->
                val found = source.place(at.first, at.second)
                "$name | area=${found?.name} | detail=${found?.detail}"
            } + "XONG"
        }
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(16.dp)) {
            lines.forEach { Text(it) }
        }
    }
}
