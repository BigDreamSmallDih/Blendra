<p align="center"><img src="docs/brand/logo-android.png" alt="Logo Blendra" width="144"></p>

# Blendra

[English](README.md) | [Bahasa Indonesia](README.id.md)

**Aplikasi modeling 3D gratis dan open source untuk HP Android, dibuat supaya bisa dikerjakan bareng AI.**

![Robot teal lucu dengan pita dan earphone coral, dibuat langsung di Blendra oleh AI lewat MCP](docs/showcase/mcp-robot.svg)

*Showcase: robot ini dibuat langsung di viewport Blendra oleh AI yang tersambung lewat MCP, lalu ditangkap dengan
tool `screenshot`. Ini tangkapan viewport sungguhan, bukan render promosi.*

| Landing page hosted | Halaman masuk |
|---|---|
| ![Landing page Blendra dengan logo kubus dan judul "3D modeling on your phone, built together with an AI"](docs/showcase/website-home.svg) | ![Halaman masuk Blendra dengan tombol Continue with Google](docs/showcase/website-signin.svg) |

Blendra adalah editor 3D Android native yang independen (Kotlin, Jetpack Compose, Google Filament). Tata letaknya terinspirasi Blender,
tetapi **bukan** port Blender dan tidak berafiliasi dengan Blender Foundation. Fitur andalannya: AI seperti Claude bisa tersambung lewat
Model Context Protocol (MCP) dan membuat model bersamamu, sementara kamu menontonnya di layar HP.

> **Status: masih awal dan cepat berubah.** Kodenya diuji oleh CI (tes unit Android dan tes server), tetapi baru sedikit diuji di
> perangkat sungguhan. Mungkin masih ada yang kasar, tolong laporkan.

## Fitur

**Editor**
- Editor landscape dengan antarmuka ringkas dan cozy: toolbar, viewport 3D, daftar objek dan panel properti, gizmo sumbu.
- Delapan bentuk dasar: kubus, bola, silinder, kerucut, torus, kapsul, bidang, baji.
- Select, Move, Rotate, Scale dengan handle di layar, atau ketik angka persis. Perubahan scene bisa di-undo dan di-redo, termasuk yang dikerjakan AI.
- Warna, kekasaran, dan logam per objek. Ganti nama, sembunyikan, duplikat, hapus (dengan konfirmasi).
- Simpan dan buka project (JSON), impor dan ekspor GLB (untuk Blender, Godot, Unity), simpan otomatis, dan menu awal dengan template.
- Sepuluh tema warna antarmuka (Studio Dark, Studio Light, Dark High Contrast, Catppuccin Mocha dan Latte, Rosé Pine, Gruvbox Dark, Nord, Cozy Cocoa, Cozy Cream). Latar viewport 3D tetap gelap di semua tema.
- Bahasa Inggris dan Bahasa Indonesia. Blen, maskot pixel, memandu tur tombol dan menunjukkan apa yang sedang dikerjakan AI.

**DraMesh 1.4 (mesin mesh)**
- Mesh bebas dari titik dan sisi, benda putar (lathe: vas, roda), extrude dari denah.
- Gabung (join), cermin (simetri), ubah bentuk dasar jadi mesh, Loop subdivide, haluskan, bevel (chamfer), array (deret dan cincin), taper dan twist.
- Mode Edit: pilih vertex, edge, dan face, lalu grab, extrude, inset, merge, delete, subdivide, flip, scale, dan invert seleksi.
- Impor GLB untuk geometri segitiga dan warna dasar. Tekstur, skin, morph, dan animasi belum didukung.
- Kode geometri murni dan diuji unit (Kotlin). Batas: 4000 titik dan 8000 segitiga per mesh, supaya tetap ringan di HP kelas bawah.

**Aero (lapisan render, di atas Filament)**
- Pencahayaan langit prosedural dan pantulan, bayangan lembut, grid lantai, garis tepi seleksi, screenshot untuk AI.

**AI lewat MCP (33 tool)**
- Tool: `create_object`, `create_objects`, `transform_object`, `transform_objects`, `set_material`, `apply_material_preset`, `set_lighting`, `rename_object`, `set_visibility`, `duplicate_object`, `delete_object` (bertanya dulu), `select_object`, `set_camera`, `frame_all`, `inspect_scene`, `screenshot`, `export_scene`, `undo`, `redo`, `get_guide`, dan tool DraMesh: `create_mesh`, `update_mesh`, `get_mesh`, `create_lathe`, `create_extrude`, `join_objects`, `mirror_object`, `convert_to_mesh`, `subdivide_mesh`, `smooth_mesh`, `bevel_mesh`, `array_object`, `deform_mesh`.
- AI hanya mendapat daftar tetap itu. Ia tidak bisa membaca file perangkat atau menjalankan perintah. Semua perintah divalidasi, menghapus selalu bertanya dulu, dan setiap perubahan bisa di-undo.
- Panduan bawaan untuk AI (`get_guide`): koordinat, alur kerja, dan tips DraMesh.
- Masuk dengan Google (opsional): tiap akun punya koneksi pribadi sendiri. Servernya dapat berjalan di free plan Cloudflare Workers, sesuai batas plan tersebut. Server hosted juga punya landing page kecil di root yang menjelaskan cara menyambungkan AI.

## Privasi dan keamanan

AI hanya menerima hasil tool yang ia minta: struktur scene dari `inspect_scene`, gambar viewport dari `screenshot`,
dan GLB dari `export_scene`, yang dikirim lewat relay ke penyedia AI-mu. Tidak ada tool untuk membaca file perangkat
atau menjalankan perintah. Masuk dengan Google mengaitkan akun itu ke relay pribadinya sendiri.

## Coba sekarang

1. Unduh APK pre-release terbaru dari **GitHub Releases**, atau build pengembangan dari tab **Actions** (buka run hijau paling baru, lalu *Artifacts*), atau build sendiri (di bawah). Versi saat ini: **0.1.4**. Saat ini Android adalah satu-satunya platform yang didukung.
2. Pasang di HP Android 8.0+ yang mendukung OpenGL ES 3.0. Pilih tema, ikuti tur bareng Blen, lalu mulai membuat model.
3. Untuk membuat model bersama AI: ketuk **MCP** di app, lalu ikuti [`mcp-server/README.md`](mcp-server/README.md) untuk menjalankan server gratismu sendiri dan menambahkannya sebagai konektor.
   Masuk dengan Google butuh OAuth client Google Cloud: [`docs/google-sign-in-setup.md`](docs/google-sign-in-setup.md).

## Build

Kebutuhan: JDK 17+, Android SDK platform 35, Node 20+ (untuk `mcp-server/`).

```bash
./gradlew :app:testDebugUnitTest   # tes unit
./gradlew :app:assembleDebug       # APK di app/build/outputs/apk/debug/
cd mcp-server && npm install && npm test
```

Sumbu: Y ke atas (seperti glTF), berbeda dengan Blender yang Z ke atas.

## Struktur proyek

```
app/          Aplikasi Android (Compose + Filament, DraMesh, Aero, klien relay MCP)
mcp-server/   Server MCP TypeScript (Cloudflare Worker + Node), beserta tes
docs/         Arsitektur, catatan keputusan, panduan setup, lisensi
.github/      CI (GitHub Actions)
```

Lihat [`docs/architecture.md`](docs/architecture.md) dan [`docs/decisions/`](docs/decisions/).

## Berkontribusi dan lisensi

Kontribusi sangat diterima: lihat [`CONTRIBUTING.md`](CONTRIBUTING.md). Blendra dirilis dengan [lisensi MIT](LICENSE).
Komponen pihak ketiga tercantum di [`docs/licenses/THIRD-PARTY.md`](docs/licenses/THIRD-PARTY.md).

Dibuat oleh **Langit** (BigDreamSmallDih) bersama **Claude**.
