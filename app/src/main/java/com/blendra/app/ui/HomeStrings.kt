package com.blendra.app.ui

/** Texts of the start menu, theme picker, tutorial and contributors screens. */
data class HomeText(
    val tagline: String, val newProject: String, val openFile: String, val tutorial: String, val contributors: String,
    val settings: String, val recent: String, val templates: String, val lastSession: String, val noRecent: String,
    val continueLabel: String, val templateEmpty: String, val templateEmptyDesc: String,
    val templateStudio: String, val templateStudioDesc: String, val templatePlayground: String, val templatePlaygroundDesc: String,
    val chooseTheme: String, val chooseThemeHint: String, val theme: String, val continueButton: String,
    val next: String, val back: String, val done: String, val skip: String, val stepOf: String,
    val roleOwner: String, val roleProgrammer: String, val madeBy: String, val goHome: String, val help: String,
    val engineLabel: String, val untitledProject: String, val deleteProject: String, val deleteProjectBody: String,
) {
    fun objectCount(n: Int) = if (this === IndonesianHome) "$n objek" else if (n == 1) "1 object" else "$n objects"
    fun deleteProjectTitle(name: String) = if (this === IndonesianHome) "Hapus \"$name\"?" else "Delete \"$name\"?"
}

val EnglishHome = HomeText(
    tagline = "3D modeling for your phone, built together with AI",
    newProject = "New project", openFile = "Open file", tutorial = "Tutorial", contributors = "Contributors",
    settings = "Settings", recent = "Recent", templates = "Templates", lastSession = "Last session",
    noRecent = "Nothing here yet. Start a new project and it will show up here.",
    continueLabel = "Continue", templateEmpty = "Empty", templateEmptyDesc = "A blank scene",
    templateStudio = "Studio", templateStudioDesc = "A floor with a cube, a sphere and a cylinder",
    templatePlayground = "Playground", templatePlaygroundDesc = "One of every shape in a row",
    chooseTheme = "Choose your theme", chooseThemeHint = "You can change it later in Settings.", theme = "Theme",
    continueButton = "Continue", next = "Next", back = "Back", done = "Done", skip = "Skip", stepOf = "of",
    roleOwner = "Creator and owner", roleProgrammer = "Programmer, regular updates", madeBy = "Made with Blen",
    goHome = "Home", help = "Help", engineLabel = "DraMesh 1.4 · Aero",
    untitledProject = "Untitled project", deleteProject = "Delete project",
    deleteProjectBody = "This removes it from Recent on this device. Files you exported are not affected.",
)

val IndonesianHome = HomeText(
    tagline = "Modeling 3D di HP kamu, dibuat bareng AI",
    newProject = "Project baru", openFile = "Buka file", tutorial = "Tutorial", contributors = "Kontributor",
    settings = "Pengaturan", recent = "Terbaru", templates = "Template", lastSession = "Sesi terakhir",
    noRecent = "Belum ada apa-apa. Mulai project baru dan akan muncul di sini.",
    continueLabel = "Lanjutkan", templateEmpty = "Kosong", templateEmptyDesc = "Scene kosong",
    templateStudio = "Studio", templateStudioDesc = "Lantai dengan kubus, bola, dan silinder",
    templatePlayground = "Taman bermain", templatePlaygroundDesc = "Satu dari setiap bentuk berjajar",
    chooseTheme = "Pilih tema kamu", chooseThemeHint = "Bisa diganti nanti di Pengaturan.", theme = "Tema",
    continueButton = "Lanjut", next = "Berikut", back = "Kembali", done = "Selesai", skip = "Lewati", stepOf = "dari",
    roleOwner = "Pembuat dan pemilik", roleProgrammer = "Programmer, pembaruan rutin", madeBy = "Dibuat bersama Blen",
    goHome = "Beranda", help = "Bantuan", engineLabel = "DraMesh 1.4 · Aero",
    untitledProject = "Project tanpa judul", deleteProject = "Hapus project",
    deleteProjectBody = "Project ini dihapus dari daftar Terbaru di perangkat ini. File yang sudah kamu ekspor tidak terpengaruh.",
)

fun homeTextFor(s: Strings): HomeText = if (s === IndonesianStrings) IndonesianHome else EnglishHome

class TutorialStep(val title: String, val body: String)

fun tutorialSteps(s: Strings): List<TutorialStep> = if (s === IndonesianStrings) listOf(
    TutorialStep("Selamat datang di Blendra", "Blendra adalah editor 3D di HP. Layarnya landscape: menu di atas, alat di kiri, viewport 3D di tengah, daftar objek dan properti di kanan."),
    TutorialStep("Menggerakkan kamera", "Geser satu jari untuk memutar, dua jari untuk menggeser dan zoom. Ketuk gizmo sumbu di pojok kanan atas untuk melihat dari depan, samping, atau atas."),
    TutorialStep("Menambah dan memilih bentuk", "Menu Add punya kubus, bola, silinder, kerucut, torus, kapsul, bidang, dan baji. Ketuk objek untuk memilihnya, lalu pakai alat Move, Rotate, atau Scale di kiri."),
    TutorialStep("Warna dan material", "Pilih objek, lalu di panel kanan ada warna, kekasaran (Rough), dan logam (Metal). Logam memantulkan langit studio, jadi coba kekasaran rendah."),
    TutorialStep("Menyambungkan AI lewat MCP", "Ketuk MCP di atas, isi alamat server dan token, lalu tambahkan alamat yang sama sebagai konektor di Claude. Setelah tersambung, Blen muncul dan mengerjakan apa yang AI minta."),
    TutorialStep("DraMesh 1.2", "AI bisa membuat bentuk bebas (mesh, lathe, extrude), menggabung dan mencerminkan bagian, menghaluskan, bevel, membuat deretan salinan (array), dan melengkung atau memuntir bentuk. Minta AI membaca panduan Blen dulu (get_guide)."),
    TutorialStep("Simpan dan ekspor", "File > Save menyimpan project, File > Export GLB menghasilkan model untuk game atau Blender. Pekerjaanmu juga disimpan otomatis dan bisa dilanjutkan dari menu awal."),
) else listOf(
    TutorialStep("Welcome to Blendra", "Blendra is a 3D editor on your phone. The screen is landscape: menus on top, tools on the left, the 3D viewport in the middle, and the object list and properties on the right."),
    TutorialStep("Moving the camera", "Drag with one finger to orbit, with two fingers to pan and zoom. Tap the axis gizmo in the top right to look from the front, side or top."),
    TutorialStep("Adding and selecting shapes", "The Add menu has cube, sphere, cylinder, cone, torus, capsule, plane and wedge. Tap an object to select it, then use Move, Rotate or Scale on the left."),
    TutorialStep("Colour and material", "With an object selected, the right panel has colour, roughness (Rough) and metal (Metal). Metal reflects the studio sky, so try a low roughness."),
    TutorialStep("Connecting AI through MCP", "Tap MCP at the top, enter the server address and token, then add the same address as a connector in Claude. Once connected, Blen appears and works on whatever the AI asks for."),
    TutorialStep("DraMesh 1.2", "The AI can build free-form shapes (mesh, lathe, extrude), join and mirror parts, smooth, bevel, repeat parts with arrays, and taper or twist shapes. Ask it to read the Blen guide first (get_guide)."),
    TutorialStep("Save and export", "File > Save stores the project, File > Export GLB gives a model for games or Blender. Your work is also saved automatically and can be continued from the start menu."),
)
