package com.blendra.app.ui

import androidx.compose.runtime.compositionLocalOf

enum class Language(val code: String, val label: String) {
    EN("en", "English"),
    ID("id", "Bahasa Indonesia");

    companion object {
        /** English is the default. */
        fun fromCode(code: String?): Language = values().firstOrNull { it.code == code } ?: EN
    }
}

/** Every user-visible text of the app, for one language. */
data class Strings(
    // menus
    val file: String, val edit: String, val view: String, val select: String, val add: String, val objectMenu: String,
    val mcp: String, val openProject: String, val saveProject: String, val exportGlb: String, val settings: String,
    val undo: String, val redo: String, val resetView: String, val frameSelected: String, val grid: String,
    val sidePanel: String, val none: String, val cube: String, val sphere: String, val cylinder: String,
    val cone: String, val torus: String, val capsule: String, val plane: String, val wedge: String,
    val duplicate: String, val delete: String, val objectMode: String,
    val moveTool: String, val rotateTool: String, val scaleTool: String, val showObject: String, val hideObject: String, val emptyScene: String,
    // viewport and panels
    val userPerspective: String, val collection: String, val sceneCollection: String, val noActiveObject: String,
    val location: String, val rotation: String, val scale: String, val material: String, val rough: String, val metal: String,
    // files
    val fileUnreadable: String, val cannotOpen: String, val projectSaved: String, val saveFailed: String,
    val importGlb: String, val glbImportFailed: String, val glbImported: String, val glbImportedReduced: String,
    val glbExported: String, val glbFailed: String, val nothingToExport: String,
    // dialogs
    val deleteBody: String, val cancel: String, val openProjectTitle: String, val openProjectBody: String,
    val open: String, val ok: String, val close: String, val allow: String, val deny: String,
    // mcp
    val mcpTitle: String, val serverAddress: String, val deviceToken: String, val mcpInfo: String,
    val connect: String, val disconnect: String, val notConnected: String, val connecting: String,
    val connected: String, val retrying: String, val mcpAsks: String,
    val signInGoogle: String, val signingIn: String, val signOut: String, val signedInAs: String, val signInFailed: String,
    val orManual: String,
    // settings
    val language: String, val showBlen: String,
    val fontLabel: String, val fontImport: String, val fontReset: String, val fontCustom: String, val fontBad: String,
    // Blen
    val blenIdle: String, val blenCreating: String, val blenMoving: String, val blenPainting: String,
    val blenDeleting: String, val blenWorking: String,
) {
    fun openedProject(n: Int) = if (this === IndonesianStrings) "Project dibuka ($n objek)" else "Opened project ($n objects)"
    fun deleteTitle(name: String) = if (this === IndonesianStrings) "Hapus $name?" else "Delete $name?"
    fun mcpDeletePrompt(name: String) = if (this === IndonesianStrings) "MCP ingin menghapus \"$name\"." else "MCP wants to delete \"$name\"."
    fun retryingWith(reason: String) = "$retrying: $reason"
    fun blenCreatingNamed(name: String) = "$blenCreating $name"
}

val EnglishStrings = Strings(
    file = "File", edit = "Edit", view = "View", select = "Select", add = "Add", objectMenu = "Object",
    mcp = "MCP", openProject = "Open Project…", saveProject = "Save Project…", exportGlb = "Export GLB…", settings = "Settings…",
    undo = "Undo", redo = "Redo", resetView = "Reset View", frameSelected = "Frame Selected", grid = "Grid",
    sidePanel = "Side Panel", none = "None", cube = "Cube", sphere = "Sphere", cylinder = "Cylinder",
    cone = "Cone", torus = "Torus", capsule = "Capsule", plane = "Plane", wedge = "Wedge",
    duplicate = "Duplicate", delete = "Delete", objectMode = "Object Mode",
    moveTool = "Move", rotateTool = "Rotate", scaleTool = "Scale", showObject = "Show object", hideObject = "Hide object", emptyScene = "No objects yet — use the Add menu to start.",
    userPerspective = "User Perspective", collection = "Collection", sceneCollection = "Scene Collection",
    noActiveObject = "No active object", location = "Location", rotation = "Rotation", scale = "Scale",
    material = "Material", rough = "Rough", metal = "Metal",
    fileUnreadable = "Could not read that file (or it is too large)", cannotOpen = "Cannot open",
    projectSaved = "Project saved", saveFailed = "Could not save the project", importGlb = "Import GLB…", glbImportFailed = "Could not import the GLB", glbImported = "Imported model", glbImportedReduced = "Imported model (simplified to fit the mesh limits)",
    glbExported = "Exported GLB",
    glbFailed = "Could not export the GLB", nothingToExport = "Nothing visible to export",
    deleteBody = "You can bring it back with Edit > Undo.", cancel = "Cancel", openProjectTitle = "Open project?",
    openProjectBody = "This replaces the current scene. Unsaved changes are lost.", open = "Open", ok = "OK",
    close = "Close", allow = "Allow", deny = "Deny",
    mcpTitle = "MCP connection", serverAddress = "Server address (wss://...)", deviceToken = "Device token",
    mcpInfo = "An AI can add, move, paint and delete objects through MCP while this is on. Deleting always asks you first, " +
        "and every change can be undone. It works only while the app is open.",
    connect = "Connect", disconnect = "Disconnect", notConnected = "Not connected", connecting = "Connecting...",
    connected = "Connected", retrying = "Retrying", mcpAsks = "MCP asks",
    signInGoogle = "Continue with Google", signingIn = "Signing in...", signOut = "Sign out", signedInAs = "Signed in as",
    signInFailed = "Sign-in failed", orManual = "or enter a server and token yourself",
    language = "Language", showBlen = "Show Blen",
    fontLabel = "Font", fontImport = "Use my own font", fontReset = "Back to default", fontCustom = "Your font", fontBad = "Pick .ttf or .otf font files",
    blenIdle = "Blen is waiting", blenCreating = "Blen is making", blenMoving = "Blen is moving",
    blenPainting = "Blen is painting", blenDeleting = "Blen is cleaning up", blenWorking = "Blen is working",
)

val IndonesianStrings = Strings(
    file = "File", edit = "Edit", view = "Tampilan", select = "Pilih", add = "Tambah", objectMenu = "Objek",
    mcp = "MCP", openProject = "Buka Project…", saveProject = "Simpan Project…", exportGlb = "Ekspor GLB…", settings = "Pengaturan…",
    undo = "Urungkan", redo = "Ulangi", resetView = "Reset Tampilan", frameSelected = "Fokus ke Pilihan", grid = "Grid",
    sidePanel = "Panel Samping", none = "Tidak ada", cube = "Kubus", sphere = "Bola", cylinder = "Silinder",
    cone = "Kerucut", torus = "Torus", capsule = "Kapsul", plane = "Bidang", wedge = "Baji",
    duplicate = "Duplikat", delete = "Hapus", objectMode = "Mode Objek",
    moveTool = "Geser", rotateTool = "Putar", scaleTool = "Skala", showObject = "Tampilkan objek", hideObject = "Sembunyikan objek", emptyScene = "Belum ada objek — pakai menu Tambah untuk mulai.",
    userPerspective = "Perspektif Pengguna", collection = "Koleksi", sceneCollection = "Koleksi Scene",
    noActiveObject = "Tidak ada objek aktif", location = "Posisi", rotation = "Rotasi", scale = "Skala",
    material = "Material", rough = "Kasar", metal = "Logam",
    fileUnreadable = "File tidak bisa dibaca (atau terlalu besar)", cannotOpen = "Tidak bisa membuka",
    projectSaved = "Project disimpan", saveFailed = "Project gagal disimpan", importGlb = "Impor GLB…", glbImportFailed = "GLB gagal diimpor", glbImported = "Model diimpor", glbImportedReduced = "Model diimpor (disederhanakan agar muat batas mesh)",
    glbExported = "GLB diekspor",
    glbFailed = "GLB gagal diekspor", nothingToExport = "Tidak ada objek terlihat untuk diekspor",
    deleteBody = "Bisa dikembalikan lewat Edit > Urungkan.", cancel = "Batal", openProjectTitle = "Buka project?",
    openProjectBody = "Scene sekarang akan diganti. Perubahan yang belum disimpan hilang.", open = "Buka", ok = "OK",
    close = "Tutup", allow = "Izinkan", deny = "Tolak",
    mcpTitle = "Koneksi MCP", serverAddress = "Alamat server (wss://...)", deviceToken = "Token perangkat",
    mcpInfo = "AI bisa menambah, menggeser, mewarnai, dan menghapus objek lewat MCP selama ini aktif. Menghapus selalu " +
        "meminta izinmu dulu, dan semua perubahan bisa diurungkan. Hanya berjalan selama app terbuka.",
    connect = "Sambungkan", disconnect = "Putuskan", notConnected = "Tidak tersambung", connecting = "Menyambung...",
    connected = "Tersambung", retrying = "Mencoba lagi", mcpAsks = "MCP meminta izin",
    signInGoogle = "Masuk dengan Google", signingIn = "Sedang masuk...", signOut = "Keluar", signedInAs = "Masuk sebagai",
    signInFailed = "Gagal masuk", orManual = "atau isi server dan token sendiri",
    language = "Bahasa", showBlen = "Tampilkan Blen",
    fontLabel = "Font", fontImport = "Pakai font sendiri", fontReset = "Kembali ke bawaan", fontCustom = "Font kamu", fontBad = "Pilih file font .ttf atau .otf",
    blenIdle = "Blen menunggu", blenCreating = "Blen membuat", blenMoving = "Blen menggeser",
    blenPainting = "Blen mewarnai", blenDeleting = "Blen membereskan", blenWorking = "Blen bekerja",
)

fun stringsFor(language: Language): Strings = if (language == Language.ID) IndonesianStrings else EnglishStrings

val LocalStrings = compositionLocalOf { EnglishStrings }
