package com.mori.memorymap.navigation

/**
 * Typed destinations of the root graph (docs/navigation-contract.md: SessionEntry → Onboarding/Auth → Main).
 * [implemented] false marks a destination of the contract whose screen does not exist yet: navigating there is
 * reported, never faked. [requiresSession] routes are only reachable after a confirmed authentication and are never
 * restored without a live session (a saved route is presentation state, not proof of sign-in). [argument] names the
 * stable value an entry of the route must carry; [backTo] is the Figma Back target when it is not the previous entry.
 */
enum class AppRoute(
    val implemented: Boolean,
    val requiresSession: Boolean = true,
    val argument: RouteArgument? = null,
    val backTo: AppRoute? = null,
) {
    /** Splash 32:33 + Onboarding 32:48 / 32:85 / 32:122 (one route; pages live in OnboardingViewModel). */
    Onboarding(true, requiresSession = false),

    /** A.5 Register 32:159. */
    Register(true, requiresSession = false),

    /** Support 5 / 05 Login 42:1241. */
    Login(true, requiresSession = false),
    PhoneLogin(true, requiresSession = false),
    PermissionCamera(true),
    PermissionMicrophone(true),
    About(true),

    /** Support 7 / 07 Forgot Password 42:1274. */
    ForgotPassword(true, requiresSession = false),

    /** Support 7b Reset link sent 42:1295: after a confirmed reset request. Back and "Trở về đăng nhập" → Login. */
    ResetLinkSent(true, requiresSession = false, argument = RouteArgument.Email, backTo = Login),

    /** A.6 Permission / image 32:194: after a confirmed registration. */
    Permission(true, requiresSession = true),

    /** A.7 Permission / pin 32:212 (location): Permission / image "Cho phép truy cập ảnh". */
    PermissionLocation(true, requiresSession = true),

    /**
     * A.8 Permission / bell 32:230: Permission / pin "Cho phép khi dùng ứng dụng". "Bật thông báo" (once allowed) and
     * "Để sau" both lead to the Memory Map, which replaces the onboarding stack.
     */
    PermissionNotifications(true, requiresSession = true),

    /**
     * B.1 Memory Map 32:354: Onboarding "Bỏ qua", Permission "Để sau", successful login. Open to guests ("Bỏ qua"
     * reaches it without any session), so entering or restoring it never implies a sign-in; it shows no account data.
     * Whether guests may stay here (guest mode) is an open owner decision.
     */
    MemoryMap(true),

    // Destinations of the Memory Map prototype reactions (32:354). Not built yet: a tap is reported, never faked.

    /** Action/search → Support 29 Search 42:1694 (UI07): local search over memories saved on this device. */
    Search(true),

    /** Action/bell → 32:2153; built as "Ngày này năm trước" from memories on this device (owner request 2026-11-04). */
    Notifications(true),

    /**
     * C.3 Import Photos 32:1023 → C.4 Suggested Memory 32:1095 (UI14 B). Reached from the Memory Map's C.2 import sheet
     * (Action/Import → 32:917 → "Chọn ảnh từ thư viện"), Camera Action/Gallery and Settings "Nhập ảnh".
     */
    Import(true),

    /**
     * NavItem/Timeline → Support 27 Main Timeline 42:1639: the memories saved on this device (no session needed, like
     * Capture). Its own bottom navigation leads to the other tabs.
     */
    Timeline(true),
    Calendar(true),

    /**
     * Card/Memory/Large (Timeline, Search results) and memory markers → D.3 Memory Detail 32:1530 (UI07) for one saved
     * memory (argument: its id). Local data: no session needed.
     */
    MemoryDetail(true, argument = RouteArgument.MemoryId),
    MemoryGallery(true, argument = RouteArgument.MemoryId),
    PhotoViewer(true, argument = RouteArgument.MemoryId),

    /**
     * NavItem/Friends → 31 Friends 24:33 (UI16 E): friends from invite codes and memories shared on purpose, on the
     * cloud, so only with a live session (a guest gets Login, like Cá nhân).
     */
    Friends(true, requiresSession = true),
    GroupChats(true),
    GroupChat(true, argument = RouteArgument.GroupChatId),

    /** "Mời bạn bè" → 35 Invite Friends 24:284 (codes only, UI16 E2). */
    FriendInvite(true, requiresSession = true),
    MoriTap(true, requiresSession = true),
    FriendInviteQr(true, requiresSession = true),
    FriendInviteCode(true, requiresSession = true),
    FriendInviteLink(true, requiresSession = true),

    /** Chip "Lời mời · N" → Friends / Requests 165:355. */
    FriendRequests(true, requiresSession = true),

    /** A friend's row → Friend / Manage 502:907 for one friendship (argument: its pair id). */
    FriendManage(true, requiresSession = true, argument = RouteArgument.FriendPair),
    CloseFriends(true, requiresSession = true),
    BlockedUsers(true, requiresSession = true),
    BlockFriend(true, requiresSession = true, argument = RouteArgument.FriendPair),
    ReportFriend(true, requiresSession = true, argument = RouteArgument.FriendPair),
    ReportContent(true, requiresSession = true, argument = RouteArgument.ShareId),

    /** Manage "Gửi một ký ức" → Chat / Share Memory 160:406 for that friend (argument: the pair id). */
    ShareToFriend(true, requiresSession = true, argument = RouteArgument.FriendPair),

    /** Chat badge → Chat Streak 448:4503… for one conversation (argument: the pair id). */
    ChatStreak(true, requiresSession = true, argument = RouteArgument.FriendPair),

    /** A shared memory's row → 34 Shared Memory 24:226 (argument: the share id). */
    SharedMemoryView(true, requiresSession = true, argument = RouteArgument.ShareId),

    /**
     * NavItem/Profile → I.1 Profile 34:1487, only with a live session (it shows account data; UI06). Without a
     * session the tab opens Login instead ([AppNavigator.profileEntry]; a technical addition, Figma has no auth entry).
     */
    Profile(true, requiresSession = true),

    // Destinations of the Profile rows (34:1487). Not built yet: reported, never faked.

    /** Mori+ (owner decision 2026-11-12: paid features built, nothing charged yet). */
    MoriPlus(true),

    /** "Hộ chiếu Mori": a stamp per province reached (Mori+). */
    Passport(true),

    /** "Lửa huyền thoại": legendary streak flames (Mori+). */
    FlameLegends(true),

    /** "Viên nang thời gian": the capsules, asleep and opened (Mori+). */
    Capsules(true),

    /** "Chòm sao ký ức": each year's memories as a constellation (Mori+). */
    Constellation(true),

    /** "Lọ đom đóm": every memory a firefly in a glass jar (Mori+; replaced "Phim ký ức", owner 2026-11-17). */
    Jar(true),

    /** "Dấu chân giao nhau": places the user and a friend both stood (Mori+). */
    Crossings(true),

    /** "Bản đồ đôi": the user and one friend on one map (Mori+). */
    Duo(true),

    /** "Thế giới ký ức 3D": one's own places as a small 3D world to walk through (Mori+, 2026-11-13). */
    World3D(true),

    /** "Chuyến đi tự động": the trips found in one's memories (Mori+, 2026-11-13). */
    Trips(true),

    /** CTA "Năm … của tôi" → I.2 Life Statistics 34:1567. */
    LifeStatistics(true, requiresSession = true),

    /** "Xem lại năm của bạn" on Life Statistics → Yearly Recap 39–43 (UI20 5), local, story pages. */
    YearRecap(true, requiresSession = true),

    /** Row/Chỉnh sửa hồ sơ (no prototype reaction). */
    EditProfile(true, requiresSession = true),

    /** Edit Profile avatar → Avatar flow 486:147…486:478 (saved on this device). */
    AvatarEdit(true, requiresSession = true),

    /** Edit Profile birthday → Birthday 485:203, 488:277…488:459 (saved on this device). */
    Birthday(true, requiresSession = true),

    /** Row/Ký ức đã lưu → 42:2064. */
    SavedMemories(true, requiresSession = true),

    /**
     * Row/Quyền riêng tư (Profile and Settings) → Support 46 Privacy 42:1854 (UI15 C3). It can delete the account, so
     * only with a session, like Settings.
     */
    PrivacySettings(true, requiresSession = true),
    DataExport(true, requiresSession = true),

    /** Row/Cài đặt → Support 45 Settings 42:1781 (UI14 C); reached from Profile, so only with a session. */
    Settings(true, requiresSession = true),

    /** Settings Row/Thông báo and Row/Vị trí → Support 47 Permission Settings 42:1912 (UI15 C2). Below Settings. */
    PermissionSettings(true, requiresSession = true),

    /** Settings Row/Giao diện → Appearance preference 1076:3828 (UI15 C4). Below Settings. */
    Appearance(true, requiresSession = true),

    /** Settings Row/Trợ giúp → Support / Help + FAQ (UI20 5); local answers. Below Settings. */
    Help(true, requiresSession = true),

    /** Settings Row/Giới thiệu → open-source notices (UI20 8). Below Settings. */
    Licenses(true, requiresSession = true),

    /** Streak / Photo Badge → Photo Streak 447:3849 and its pages. Local: no session needed, like Capture. */
    PhotoStreak(true),

    /** Settings Row/Thông báo → Settings / Streak / Notification preferences 472:75. Below Settings or the streak. */
    NotificationPreferences(true),

    /** Settings Row/Đồng bộ ký ức → the opt-in sync screen (UI16 D1, inferred). Below Settings. */
    SyncSettings(true, requiresSession = true),

    /** NavItem/Camera → B.2 Camera 32:448 (+ B.3 shutter flash). Local capture: no session needed. */
    Capture(true),
    CameraStudio(true),

    /** B.4 Photo Preview 32:523 for one pending capture (argument: its file name). */
    CapturePreview(true, argument = RouteArgument.CaptureFile),

    /** B.5 Create Memory 32:545 for the same pending capture. */
    CreateMemory(true, argument = RouteArgument.CaptureFile),

    // Destinations of the Camera / Preview / Create Memory reactions. Not built yet: reported, never faked.

    /** Action/Audience, "Thay đổi" → 172:3299 (only "Chỉ mình tôi" exists without a server). */
    Audience(false),

    /** CTA/Thêm vào ký ức → 42:1588 (owner request 2026-11-04): the pending capture joins an existing memory. */
    AddToMemory(true, argument = RouteArgument.CaptureFile),

    /** Chat / Detail 160:259 with one accepted friend (owner request 2026-11-04; text only). */
    Chat(true, requiresSession = true, argument = RouteArgument.FriendPair),
    FriendMemories(true, argument = RouteArgument.PublishedMemory),
    NewAccountIntroduction(true),
}

/** Kinds of route arguments (stable values only; never secrets). */
enum class RouteArgument {
    /** The address a confirmed reset link was sent to, shown on 42:1295 and reused by "Gửi lại liên kết". */
    Email,

    /** File name of a pending capture in the app's cache (never a path or URI; validated by CaptureStore). */
    CaptureFile,

    /** Id of a saved memory (an opaque store id, never a path; an unknown id shows "not found"). */
    MemoryId,

    /** Document id of a friendship (UI16 E); one the reader is not part of shows "not friends". */
    FriendPair,
    GroupChatId,

    /** Document id of a share (UI16 E); one the reader cannot read any more shows "not found". */
    ShareId,
    PublishedMemory,
}
