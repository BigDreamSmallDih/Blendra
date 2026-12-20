# Blendra

[English](README.md) | [Bahasa Indonesia](README.id.md)

**Aplikasi modeling 3D gratis dan open source untuk HP Android, dibuat supaya bisa dikerjakan bareng AI.**

Blendra adalah editor 3D Android native yang independen (Kotlin, Jetpack Compose, Google Filament). Tata letaknya terinspirasi Blender,
tetapi **bukan** port Blender dan tidak berafiliasi dengan Blender Foundation. Fitur andalannya: AI seperti Claude bisa tersambung lewat
Model Context Protocol (MCP) dan membuat model bersamamu, sementara kamu menontonnya di layar HP.

> **Status: masih awal dan cepat berubah.** Kodenya diuji oleh CI (tes unit Android dan tes server), tetapi baru sedikit diuji di
> perangkat sungguhan. Mungkin masih ada yang kasar, tolong laporkan.

## Fitur

**Editor**
- Editor landscape dengan antarmuka ringkas dan cozy: toolbar, viewport 3D, daftar objek dan panel properti, gizmo sumbu.
- Delapan bentuk dasar: kubus, bola, silinder, kerucut, torus, kapsul, bidang, baji.
- Select, Move, Rotate, Scale dengan handle di layar, atau ketik angka persis. Undo dan redo untuk semuanya, termasuk yang dikerjakan AI.
- Warna, kekasaran, dan logam per objek. Ganti nama, sembunyikan, duplikat, hapus (dengan konfirmasi).
- Simpan dan buka project (JSON), ekspor scene ke GLB (untuk Blender, Godot, Unity), simpan otomatis, dan menu awal dengan template.
- Sepuluh tema warna (Studio Dark, Studio Light, Dark High Contrast, Catppuccin Mocha dan Latte, Rose Pine, Gruvbox, Nord, Cozy Cocoa, Cozy Cream).
- Bahasa Inggris dan Bahasa Indonesia. Modo, maskot pixel, memandu tur tombol dan menunjukkan apa yang sedang dikerjakan AI.

**DraMesh (mesin mesh)**
- Mesh bebas dari titik dan sisi, benda putar (lathe: vas, roda), extrude dari denah.
- Gabung (join), cermin (simetri), ubah bentuk dasar jadi mesh, Loop subdivide, haluskan, bevel (chamfer), array (deret dan cincin), taper dan twist.
- Kode geometri murni dan diuji unit (Kotlin). Batas: 4000 titik dan 8000 segitiga per mesh, supaya tetap ringan di HP kelas bawah.

**Aero (lapisan render, di atas Filament)**
- Pencahayaan langit prosedural dan pantulan, bayangan lembut, grid lantai, garis tepi seleksi, screenshot untuk AI.

**AI lewat MCP**
- Tool: `create_object`, `create_objects`, `transform_object`, `set_material`, `rename_object`, `set_visibility`, `duplicate_object`, `delete_object` (asks you first), `select_object`, `set_camera`, `frame_all`, `inspect_scene`, `screenshot`, `export_scene`, `undo`, `redo`, `get_guide`, and the DraMesh tools: `create_mesh`, `update_mesh`, `get_mesh`, `create_lathe`, `create_extrude`, `join_objects`, `mirror_object`, `convert_to_mesh`, `subdivide_mesh`, `smooth_mesh`, `bevel_mesh`, `array_object`, `deform_mesh`.
- AI hanya mendapat daftar tetap itu. Ia tidak bisa membaca file perangkat atau menjalankan perintah. Semua perintah divalidasi, menghapus selalu bertanya dulu, dan setiap perubahan bisa di-undo.
- Panduan bawaan untuk AI (`get_guide`): koordinat, alur kerja, dan tips DraMesh.
- Masuk dengan Google (opsional): tiap akun punya koneksi pribadi sendiri. Servernya berjalan gratis di Cloudflare Workers.

## Coba sekarang

1. Unduh APK terbaru dari tab **Actions** (buka run hijau paling baru, lalu *Artifacts*), atau build sendiri (di bawah).
2. Pasang di HP Android 8.0+ yang mendukung OpenGL ES 3.0. Pilih tema, ikuti tur bareng Modo, lalu mulai membuat model.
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
