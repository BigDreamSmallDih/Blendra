# Contributing / Berkontribusi

**English**

Thanks for trying Blendra. Bug reports, ideas and pull requests are welcome.

1. Open an issue first for anything big, so we can agree on the direction.
2. Fork, make a branch, keep each pull request focused on one change.
3. Add or update tests. CI (GitHub Actions) runs the Android unit tests and the `mcp-server` tests; a pull request should be green.
4. Rules of the project: no fake or half-working features, keep it usable on low-end phones, write a short note in `docs/decisions/` for architecture changes, and never give the AI access to device files or arbitrary commands (the MCP tool list is a closed allow-list; destructive actions need confirmation).
5. Texts are written in two languages (`Strings.kt`, English and Indonesian). A test fails if one language is missing a text.

**Bahasa Indonesia**

Terima kasih sudah mencoba Blendra. Laporan bug, ide, dan pull request sangat diterima.

1. Untuk perubahan besar, buka issue dulu supaya arahnya disepakati.
2. Fork, buat branch, satu pull request untuk satu perubahan.
3. Tambah atau perbarui tes. CI (GitHub Actions) menjalankan tes Android dan tes `mcp-server`; pull request harus hijau.
4. Aturan proyek: tidak ada fitur palsu atau setengah jalan, tetap enak di HP kelas bawah, tulis catatan singkat di `docs/decisions/` untuk perubahan arsitektur, dan jangan pernah memberi AI akses ke file perangkat atau perintah bebas (daftar tool MCP itu allow-list tertutup; aksi merusak butuh konfirmasi).
5. Semua teks ditulis dua bahasa (`Strings.kt`, Inggris dan Indonesia). Ada tes yang gagal kalau salah satu bahasa kurang.
