import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { createClient } from "@supabase/supabase-js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));

function loadDevVars() {
  const varsPath = path.join(__dirname, ".dev.vars");
  if (!fs.existsSync(varsPath)) return {};

  const result = {};
  const lines = fs.readFileSync(varsPath, "utf8").split(/\r?\n/);
  for (const rawLine of lines) {
    const line = rawLine.trim();
    if (!line || line.startsWith("#")) continue;
    const eqIdx = line.indexOf("=");
    if (eqIdx <= 0) continue;
    const key = line.slice(0, eqIdx).trim();
    let value = line.slice(eqIdx + 1).trim();
    if (
      (value.startsWith('"') && value.endsWith('"')) ||
      (value.startsWith("'") && value.endsWith("'"))
    ) {
      value = value.slice(1, -1);
    }
    result[key] = value;
  }
  return result;
}

const fileVars = loadDevVars();
const SUPABASE_URL = process.env.SUPABASE_URL || fileVars.SUPABASE_URL;
const SUPABASE_KEY = process.env.SUPABASE_KEY || fileVars.SUPABASE_KEY;

if (!SUPABASE_URL || !SUPABASE_KEY) {
  console.error(
    "SUPABASE_URL dan SUPABASE_KEY wajib diisi lewat environment variable atau file backend/.dev.vars."
  );
  process.exit(1);
}

const supabase = createClient(SUPABASE_URL, SUPABASE_KEY, {
  auth: { persistSession: false, autoRefreshToken: false }
});

const SEED_USERS = [
  {
    email: "admin@example.com",
    password: "admin123",
    displayName: "Admin Demo",
    role: "admin",
    categories: [
      {
        name: "Manajemen",
        tasks: [
          {
            name: "Review data pengguna",
            description: "Pantau statistik user dan tugas di panel admin",
            completed: false,
            subtasks: [
              { title: "Cek statistik panel admin", completed: false },
              { title: "Verifikasi role akun", completed: true }
            ]
          }
        ]
      }
    ]
  },
  {
    email: "user@example.com",
    password: "user123",
    displayName: "User Demo",
    role: "user",
    categories: [
      {
        name: "Kuliah",
        tasks: [
          {
            name: "Kerjakan tugas Mobile Security",
            description: "Implementasi auth dan authorization",
            completed: false,
            subtasks: [
              { title: "Uji login dan register", completed: true },
              { title: "Uji isolasi data antar akun", completed: false }
            ]
          }
        ]
      },
      {
        name: "Pribadi",
        tasks: [
          {
            name: "Beli kebutuhan mingguan",
            description: "Daftar belanja rutin",
            completed: true,
            subtasks: []
          }
        ]
      }
    ]
  }
];

async function ensureUser(spec) {
  const { data: listData, error: listError } = await supabase.auth.admin.listUsers({
    page: 1,
    perPage: 200
  });
  if (listError) {
    throw new Error(`Gagal membaca daftar user: ${listError.message}`);
  }

  const existing = listData.users.find(
    (u) => (u.email || "").toLowerCase() === spec.email.toLowerCase()
  );

  let userId;
  if (existing) {
    const { data, error } = await supabase.auth.admin.updateUserById(existing.id, {
      password: spec.password,
      email_confirm: true,
      user_metadata: { display_name: spec.displayName }
    });
    if (error || !data.user) {
      throw new Error(`Gagal memperbarui ${spec.email}: ${error?.message}`);
    }
    userId = data.user.id;
  } else {
    const { data, error } = await supabase.auth.admin.createUser({
      email: spec.email,
      password: spec.password,
      email_confirm: true,
      user_metadata: { display_name: spec.displayName }
    });
    if (error || !data.user) {
      throw new Error(`Gagal membuat ${spec.email}: ${error?.message}`);
    }
    userId = data.user.id;
  }

  const { error: profileError } = await supabase
    .from("profiles")
    .upsert(
      {
        id: userId,
        email: spec.email,
        display_name: spec.displayName,
        role: spec.role,
        created_at: Date.now()
      },
      { onConflict: "id" }
    );

  if (profileError) {
    throw new Error(`Gagal menyimpan profil ${spec.email}: ${profileError.message}`);
  }

  return userId;
}

async function seedSampleData(userId, categories) {
  for (const cat of categories) {
    const { data: existingCat, error: catReadErr } = await supabase
      .from("categories")
      .select("id")
      .eq("user_id", userId)
      .eq("name", cat.name)
      .maybeSingle();
    if (catReadErr) {
      throw new Error(`Gagal membaca kategori ${cat.name}: ${catReadErr.message}`);
    }

    let categoryId = existingCat?.id;
    if (!categoryId) {
      const { data: insertedCat, error: catInsertErr } = await supabase
        .from("categories")
        .insert({ user_id: userId, name: cat.name })
        .select("id")
        .single();
      if (catInsertErr) {
        throw new Error(`Gagal membuat kategori ${cat.name}: ${catInsertErr.message}`);
      }
      categoryId = insertedCat.id;
    }

    for (const task of cat.tasks) {
      const { data: existingTask, error: taskReadErr } = await supabase
        .from("tasks")
        .select("id")
        .eq("user_id", userId)
        .eq("name", task.name)
        .maybeSingle();
      if (taskReadErr) {
        throw new Error(`Gagal membaca tugas ${task.name}: ${taskReadErr.message}`);
      }

      let taskId = existingTask?.id;
      if (!taskId) {
        const { data: insertedTask, error: taskInsertErr } = await supabase
          .from("tasks")
          .insert({
            user_id: userId,
            category_id: categoryId,
            name: task.name,
            description: task.description,
            completed: task.completed,
            created_at: Date.now()
          })
          .select("id")
          .single();
        if (taskInsertErr) {
          throw new Error(`Gagal membuat tugas ${task.name}: ${taskInsertErr.message}`);
        }
        taskId = insertedTask.id;
      }

      for (const sub of task.subtasks) {
        const { data: existingSub, error: subReadErr } = await supabase
          .from("subtasks")
          .select("id")
          .eq("task_id", taskId)
          .eq("title", sub.title)
          .maybeSingle();
        if (subReadErr) {
          throw new Error(`Gagal membaca subtugas ${sub.title}: ${subReadErr.message}`);
        }

        if (!existingSub) {
          const { error: subInsertErr } = await supabase.from("subtasks").insert({
            task_id: taskId,
            title: sub.title,
            completed: sub.completed
          });
          if (subInsertErr) {
            throw new Error(`Gagal membuat subtugas ${sub.title}: ${subInsertErr.message}`);
          }
        }
      }
    }
  }
}

async function main() {
  for (const spec of SEED_USERS) {
    const userId = await ensureUser(spec);
    await seedSampleData(userId, spec.categories);
    console.log(`Seeded [${spec.role}] ${spec.email} / ${spec.password} (id: ${userId})`);
  }
  console.log("Seed selesai.");
}

main().catch((err) => {
  console.error(err.message);
  process.exit(1);
});
