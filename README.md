# TaskManager Auth

Aplikasi Android sederhana untuk mencatat dan mengelola tugas sehari-hari dengan REST API yang dilengkapi **Authentication (Supabase Auth JWT)** dan **Authorization (isolasi data per user dan RBAC `user` / `admin`)**, menggunakan backend **Cloudflare Workers** dan database **Supabase (PostgreSQL)**.

- **Package name / `applicationId`:** `com.example.taskmanager_051` (3 digit NIM terakhir: `051`)
- **Backend Live Base URL:** `https://taskmanager-auth-api.krsendev.workers.dev`

## Deskripsi Tugas

Aplikasi ini dibuat untuk memenuhi tugas lanjutan:
> Melanjutkan aplikasi RESTful API tanpa security menjadi aplikasi dengan menambahkan security authentication dan authorization. Package name project mobile menggunakan 3 digit NIM terakhir, dikumpulkan dalam link GitHub.

Catatan penamaan package: pada Android/Gradle/Java, setiap segmen `applicationId` dan `package` wajib diawali huruf, sehingga digunakan `com.example.taskmanager_051`.

## Arsitektur Aplikasi

```mermaid
flowchart LR
    Android["Android App\n(com.example.taskmanager_051)"] -- "HTTPS + Authorization: Bearer JWT" --> CF["Cloudflare Workers\n(Hono + requireAuth + requireAdmin)"]
    CF -- "auth.admin / auth.getUser / DB ops" --> SB["Supabase\n(Auth + PostgreSQL + RLS)"]
```

Kunci rahasia Supabase hanya disimpan di **Cloudflare Worker Secrets** (`SUPABASE_URL` dan `SUPABASE_KEY`), tidak ditanam di dalam APK Android.

## Authentication dan Authorization

### Authentication (Siapa penggunanya)
- Registrasi (`POST /auth/register`) membuat akun melalui Supabase Auth (`email_confirm: true` agar user baru bisa langsung login untuk keperluan demo/penilaian) sekaligus menambahkan profil dengan role default `user`.
- Login (`POST /auth/login`) dan refresh (`POST /auth/refresh`) mengembalikan pasangan `accessToken` (JWT) dan `refreshToken`.
- Aplikasi Android menyimpan sesi login di **Preferences DataStore** (`task_settings`), mengirim header `Authorization: Bearer <accessToken>` di setiap request terproteksi, dan melakukan auto-refresh satu kali bila token mengembalikan HTTP `401`.
- Jika refresh token tidak valid atau sesi berakhir, sesi lokal otomatis dibersihkan dan pengguna diarahkan kembali ke layar login.
- Logout (`POST /auth/logout`) mencabut sesi di backend (best effort) lalu menghapus sesi dan cache lokal di perangkat.

### Authorization (Apa yang boleh diakses)
1. **Isolasi kepemilikan data (`user_id`):**
   - Setiap baris `categories` dan `tasks` terikat ke `user_id` milik pembuatnya (dan `subtasks` dicek lewat `tasks.user_id`).
   - Query `GET /categories` dan `GET /tasks` hanya mengembalikan data milik user yang sedang login.
   - Percobaan mengubah atau menghapus kategori, tugas, atau subtugas milik user lain ditolak dengan HTTP `403 Forbidden` (atau `404 Not Found` jika ID tidak ada).
2. **Role-Based Access Control (RBAC `user` / `admin`):**
   - Setiap akun memiliki `role` pada tabel `public.profiles` (`user` atau `admin`, default `user`).
   - Endpoint `/admin/overview` dan `/admin/users` dilindungi middleware `requireAdmin`; akun dengan role `user` ditolak dengan HTTP `403 Forbidden`.
   - Di aplikasi Android, kartu **Panel Admin** hanya ditampilkan ketika akun yang login memiliki role `admin`.
   - Promosi akun menjadi `admin` hanya dilakukan lewat SQL di Supabase sehingga tidak ada endpoint publik yang bisa menaikkan role sendiri.

## Seed Database dan Akun Demo (Admin dan User Biasa)

Repository ini menyediakan seed untuk 2 akun demo beserta contoh kategori, tugas, dan subtugas:

| Role | Email | Password | Display Name | Data Contoh |
|---|---|---|---|---|
| `admin` | `admin@example.com` | `admin123` | `Admin Demo` | Kategori `Manajemen`, 1 tugas, 2 subtugas |
| `user` | `user@example.com` | `user123` | `User Demo` | Kategori `Kuliah` dan `Pribadi`, 2 tugas, 2 subtugas |

### Cara 1: Otomatis via Script Backend (Direkomendasikan)
Script `backend/seed.mjs` membuat akun di Supabase Auth (terkonfirmasi langsung), menyimpan profil dan role di `public.profiles`, serta mengisi data contoh secara idempotent (aman dijalankan berulang kali).

1. Salin `backend/.dev.vars.example` menjadi `backend/.dev.vars` (atau set environment variable `SUPABASE_URL` dan `SUPABASE_KEY`).
2. Isi `SUPABASE_URL` dan `SUPABASE_KEY` dengan nilai dari **Supabase -> Project Settings -> API**.
3. Jalankan:
   ```bash
   cd backend
   npm install
   npm run seed
   ```
   *(File `backend/.dev.vars` sudah masuk `.gitignore` agar secret tidak ikut ter-commit.)*

### Cara 2: Manual via Register dan SQL Editor
1. Daftarkan kedua akun (`admin@example.com` / `admin123` dan `user@example.com` / `user123`) melalui aplikasi Android atau endpoint `POST /auth/register`.
2. Buka **Supabase -> SQL Editor**, lalu jalankan isi file [supabase/seed.sql](supabase/seed.sql) untuk mengatur role `admin` dan mengisi data contoh kedua akun.

## Fitur Aplikasi

- Layar **Login & Register** dengan validasi email, nama tampilan, dan password (minimal 6 karakter).
- Auto-login saat aplikasi dibuka ulang jika sesi masih valid.
- Kartu profil aktif menampilkan nama tampilan, email, badge role (`user` / `admin`), switch filter tugas belum selesai, tombol Refresh, dan Logout.
- **Panel Admin** (khusus role `admin`) untuk memuat statistik total user, kategori, tugas, dan tugas selesai.
- Kelola **kategori** (tambah, pilih, hapus) terisolasi per user.
- CRUD **tugas** (tambah, tampil, edit, hapus, tandai selesai) dengan pilihan kategori opsional.
- Checklist **subtugas** di dalam setiap tugas (tambah, centang selesai, hapus).
- Pesan error jaringan/otorisasi ditampilkan di layar tanpa force close.

## Struktur Database Supabase (PostgreSQL)

Skema penuh tersedia di [supabase/schema.sql](supabase/schema.sql), skrip migrasi dari project sebelumnya di [supabase/migration_auth.sql](supabase/migration_auth.sql), dan seed data contoh di [supabase/seed.sql](supabase/seed.sql).

```mermaid
erDiagram
    profiles ||--o{ categories : "memiliki"
    profiles ||--o{ tasks : "memiliki"
    categories ||--o{ tasks : "mengelompokkan"
    tasks ||--o{ subtasks : "memiliki"

    profiles {
        UUID id PK "FK auth.users(id)"
        TEXT email UK "not null, unique"
        TEXT display_name "default ''"
        TEXT role "user | admin"
        BIGINT created_at "epoch millis"
    }

    categories {
        BIGINT id PK "identity"
        UUID user_id FK "auth.users(id), unique(user_id, name)"
        TEXT name "not null"
    }

    tasks {
        BIGINT id PK "identity"
        UUID user_id FK "auth.users(id)"
        BIGINT category_id FK "nullable, ON DELETE SET NULL"
        TEXT name "not null"
        TEXT description "default ''"
        BOOLEAN completed "default false"
        BIGINT created_at "epoch millis"
    }

    subtasks {
        BIGINT id PK "identity"
        BIGINT task_id FK "not null, ON DELETE CASCADE"
        TEXT title "not null"
        BOOLEAN completed "default false"
    }
```

Seluruh 4 tabel (`profiles`, `categories`, `tasks`, `subtasks`) mengaktifkan **Row Level Security (RLS)** tanpa policy publik, sehingga akses langsung menggunakan anon key diblokir dan semua operasi melewati Cloudflare Workers.

### Penyimpanan Lokal (DataStore)

Preferences DataStore (`task_settings`) menyimpan preferensi dan sesi pengguna:
- `only_not_completed`: status filter switch (default `true`).
- `access_token`, `refresh_token`: token sesi Supabase Auth.
- `user_id`, `user_email`, `user_display_name`, `user_role`: ringkasan profil user aktif.

## Endpoint API Cloudflare Workers

**Live Base URL:** `https://taskmanager-auth-api.krsendev.workers.dev`

### Endpoint Publik (Tanpa Token)

| Method | Endpoint | Fungsi |
|---|---|---|
| `GET` | `/health` | Cek status server Worker |
| `POST` | `/auth/register` | Daftar akun baru (`{ "email", "password", "displayName" }`) |
| `POST` | `/auth/login` | Login (`{ "email", "password" }`) |
| `POST` | `/auth/refresh` | Perbarui sesi (`{ "refreshToken" }`) |

### Endpoint Terproteksi (`Authorization: Bearer <accessToken>`)

| Method | Endpoint | Fungsi |
|---|---|---|
| `GET` | `/auth/me` | Ambil profil user yang sedang login |
| `POST` | `/auth/logout` | Logout dan cabut sesi |
| `GET` | `/categories` | Ambil kategori milik user aktif |
| `POST` | `/categories` | Tambah kategori baru milik user aktif |
| `DELETE` | `/categories/:id` | Hapus kategori milik user aktif (`403` jika milik user lain) |
| `GET` | `/tasks` | Ambil tugas milik user aktif *(opsional `?onlyNotCompleted=true`)* |
| `POST` | `/tasks` | Tambah tugas baru milik user aktif |
| `PUT` | `/tasks/:id` | Edit atau ubah status selesai tugas milik user aktif |
| `DELETE` | `/tasks/:id` | Hapus tugas milik user aktif |
| `POST` | `/tasks/:taskId/subtasks` | Tambah subtugas pada tugas milik user aktif |
| `PUT` | `/subtasks/:id` | Edit atau ubah status selesai subtugas milik user aktif |
| `DELETE` | `/subtasks/:id` | Hapus subtugas milik user aktif |

### Endpoint Khusus Admin (`Authorization: Bearer <accessToken>` + role `admin`)

| Method | Endpoint | Fungsi |
|---|---|---|
| `GET` | `/admin/overview` | Ringkasan total user, kategori, tugas, dan tugas selesai (`403` untuk non-admin) |
| `GET` | `/admin/users` | Daftar profil user (`id`, `email`, `displayName`, `role`, `createdAt`) |

## Struktur Folder Utama

```text
TaskManager_Auth/
├── supabase/
│   ├── schema.sql                # Skema penuh 4 tabel + index + RLS
│   ├── migration_auth.sql        # Migrasi dari skema 3 tabel sebelumnya
│   └── seed.sql                  # Seed role & data contoh (SQL Editor)
├── backend/
│   ├── package.json
│   ├── tsconfig.json
│   ├── wrangler.toml             # Konfigurasi Worker taskmanager-auth-api
│   ├── seed.mjs                  # Script seed 2 user + data contoh
│   ├── .dev.vars.example         # Contoh variabel lokal (tanpa secret asli)
│   └── src/
│       └── index.ts              # REST API Hono + Auth/Authz middleware
└── app/src/main/java/com/example/taskmanager_051/
    ├── MainActivity.kt
    ├── data/
    │   ├── ApiConfig.kt          # BASE_URL Cloudflare Worker
    │   ├── ApiClient.kt          # HTTP client dengan Bearer token
    │   ├── AuthModels.kt         # AuthUser, AuthSession, AdminOverview, Exception
    │   ├── Category.kt
    │   ├── Task.kt
    │   ├── Subtask.kt
    │   ├── TaskWithDetails.kt
    │   ├── DataStoreSettings.kt  # Sesi login & preferensi filter
    │   └── Repository.kt         # Auto-refresh token & wrapper API
    └── ui/
        ├── Event.kt
        ├── UIState.kt
        ├── ViewModel.kt
        ├── Screen.kt             # AuthScreen, MainScreen, AccountCard, AdminCard
        └── theme/
```

## Cara Setup & Deploy

### 1. Setup Database Supabase
- **Project Supabase baru:** jalankan seluruh isi `supabase/schema.sql` di **SQL Editor**.
- **Project Supabase lama (yang sudah punya `categories`, `tasks`, `subtasks`):** bersihkan data tes lama tanpa `user_id` jika ada, lalu jalankan isi `supabase/migration_auth.sql` di **SQL Editor**.
- Ambil **Project URL** dan **Secret / `service_role` key** di **Project Settings -> API** (jangan di-commit ke GitHub).

### 2. Jalankan Seed 2 User
Gunakan salah satu cara pada bagian **Seed Database dan Akun Demo** di atas (disarankan `cd backend && npm run seed`).

### 3. Deploy Backend Cloudflare Workers
```bash
cd backend
npm install
npm run typecheck
npx wrangler login
npx wrangler secret put SUPABASE_URL
npx wrangler secret put SUPABASE_KEY
npx wrangler deploy
```
Setelah deploy, pastikan `BASE_URL` di `app/src/main/java/com/example/taskmanager_051/data/ApiConfig.kt` sesuai dengan URL Worker milikmu (default: `https://taskmanager-auth-api.krsendev.workers.dev`).

Untuk mempromosikan akun lain menjadi `admin` secara manual di **Supabase -> SQL Editor**:
```sql
update public.profiles
set role = 'admin'
where email = 'email_akun_kamu@example.com';
```

### 4. Jalankan Aplikasi Android
1. Buka root folder `TaskManager_Auth` di **Android Studio**.
2. Tunggu Gradle Sync selesai.
3. Jalankan di emulator atau HP Android (**minSdk 34** / Android 14+, **compileSdk 37**, **targetSdk 37**) yang terhubung ke internet.

## Tutorial Penggunaan & Pengujian

### Di Aplikasi Android
1. **Login sebagai user biasa:** masukkan `user@example.com` / `user123` -> klik **Masuk**.
   - Kamu akan melihat `Role: user`, kategori `Kuliah` dan `Pribadi`, serta tugas milik `User Demo` (tanpa kartu **Panel Admin**).
2. **Coba fitur CRUD:**
   - Tambah kategori baru di kartu **Kategori**.
   - Buat tugas baru, pilih kategori lewat chip, lalu klik **Simpan**.
   - Tambah subtugas di dalam kartu tugas, centang selesai, atau hapus.
   - Nyalakan/matikan switch **Belum Selesai** untuk memfilter tugas.
3. **Cek auto-login:** tutup aplikasi lalu buka kembali; sesi tersimpan sehingga langsung masuk ke halaman utama.
4. **Logout lalu login sebagai admin:** klik **Logout**, lalu login dengan `admin@example.com` / `admin123`.
   - Data milik `User Demo` tidak muncul (isolasi kepemilikan `user_id`).
   - Kartu **Panel Admin** akan muncul di atas kartu **Kategori**; klik **Muat Statistik** untuk mengambil total user, kategori, tugas, dan tugas selesai dari `GET /admin/overview`.

### Pengujian Keamanan REST API (`curl`)
```bash
API="https://taskmanager-auth-api.krsendev.workers.dev"

# 1. Tanpa token -> HTTP 401
curl -i "$API/tasks"

# 2. Token tidak valid -> HTTP 401
curl -i -H "Authorization: Bearer invalid" "$API/tasks"

# 3. Login user biasa -> HTTP 200 (salin accessToken)
curl -s -X POST "$API/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"email":"user@example.com","password":"user123"}'

# 4. User biasa akses endpoint admin -> HTTP 403
curl -i -H "Authorization: Bearer <TOKEN_USER>" "$API/admin/overview"

# 5. User biasa menghapus tugas milik admin -> HTTP 403
curl -i -X DELETE -H "Authorization: Bearer <TOKEN_USER>" "$API/tasks/<ID_TUGAS_ADMIN>"

# 6. Login admin -> HTTP 200 (salin accessToken)
curl -s -X POST "$API/auth/login" \
  -H "Content-Type: application/json" \
  -d '{"email":"admin@example.com","password":"admin123"}'

# 7. Admin akses statistik dan daftar user -> HTTP 200
curl -i -H "Authorization: Bearer <TOKEN_ADMIN>" "$API/admin/overview"
curl -i -H "Authorization: Bearer <TOKEN_ADMIN>" "$API/admin/users"
```

## Teknologi yang Digunakan

- **Android:** Kotlin `2.2.10`, Jetpack Compose (BOM `2026.02.01`), Material 3, DataStore Preferences `1.3.0`, Lifecycle ViewModel Compose `2.11.0`, `HttpURLConnection` + `org.json`, AGP `9.5.3`
- **Backend:** Cloudflare Workers (`wrangler` `^4.177.0`), Hono `^4.7.0`, `@supabase/supabase-js` `^2.49.0`, TypeScript `^5.7.0`
- **Database & Auth:** Supabase Auth + PostgreSQL (RLS aktif)
