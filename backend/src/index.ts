import { Hono, type MiddlewareHandler } from "hono";
import { cors } from "hono/cors";
import { createClient } from "@supabase/supabase-js";

type Bindings = {
  SUPABASE_URL: string;
  SUPABASE_KEY: string;
};

type Role = "user" | "admin";

type AuthUser = {
  id: string;
  email: string;
  displayName: string;
  role: Role;
};

type Variables = {
  user: AuthUser;
  token: string;
};

type ProfileRow = {
  id: string;
  email: string;
  display_name: string;
  role: Role;
  created_at: number;
};

type CategoryRow = {
  id: number;
  name: string;
};

type SubtaskRow = {
  id: number;
  task_id: number;
  title: string;
  completed: boolean;
};

type TaskRow = {
  id: number;
  category_id: number | null;
  name: string;
  description: string;
  completed: boolean;
  created_at: number;
  categories: CategoryRow | null;
  subtasks: SubtaskRow[] | null;
};

type SubtaskOwnerRow = {
  id: number;
  task_id: number;
  tasks: { user_id: string } | { user_id: string }[] | null;
};

const TASK_SELECT =
  "id, category_id, name, description, completed, created_at, categories(id, name), subtasks(id, task_id, title, completed)";

const app = new Hono<{ Bindings: Bindings; Variables: Variables }>();

app.use(
  "*",
  cors({
    origin: "*",
    allowHeaders: ["Content-Type", "Authorization"],
    allowMethods: ["GET", "POST", "PUT", "DELETE", "OPTIONS"]
  })
);

function createSupabase(env: Bindings) {
  return createClient(env.SUPABASE_URL, env.SUPABASE_KEY, {
    auth: { persistSession: false, autoRefreshToken: false }
  });
}

function parseId(raw: string): number | null {
  const n = Number(raw);
  return Number.isInteger(n) && n > 0 ? n : null;
}

function mapTask(row: TaskRow) {
  return {
    id: row.id,
    categoryId: row.category_id,
    name: row.name,
    description: row.description,
    completed: row.completed,
    createdAt: row.created_at,
    category: row.categories ?? null,
    subtask: (row.subtasks ?? []).map((s) => ({
      id: s.id,
      taskId: s.task_id,
      title: s.title,
      completed: s.completed
    }))
  };
}

function mapProfile(row: ProfileRow): AuthUser {
  return {
    id: row.id,
    email: row.email,
    displayName: row.display_name,
    role: row.role === "admin" ? "admin" : "user"
  };
}

function getTaskOwnerId(row: SubtaskOwnerRow): string | null {
  if (!row.tasks) return null;
  if (Array.isArray(row.tasks)) {
    return row.tasks[0]?.user_id ?? null;
  }
  return row.tasks.user_id;
}

async function ensureProfile(
  env: Bindings,
  userId: string,
  email: string,
  fallbackDisplayName: string
): Promise<AuthUser> {
  const { data: existing, error: readError } = await createSupabase(env)
    .from("profiles")
    .select("id, email, display_name, role, created_at")
    .eq("id", userId)
    .maybeSingle();

  if (readError) {
    throw new Error(readError.message);
  }
  if (existing) {
    return mapProfile(existing as ProfileRow);
  }

  const displayName = fallbackDisplayName.trim() || email.split("@")[0] || "User";
  const { data: inserted, error: insertError } = await createSupabase(env)
    .from("profiles")
    .insert({
      id: userId,
      email,
      display_name: displayName,
      role: "user",
      created_at: Date.now()
    })
    .select("id, email, display_name, role, created_at")
    .single();

  if (insertError) {
    throw new Error(insertError.message);
  }
  return mapProfile(inserted as ProfileRow);
}

const requireAuth: MiddlewareHandler<{
  Bindings: Bindings;
  Variables: Variables;
}> = async (c, next) => {
  const header = c.req.header("Authorization") ?? "";
  if (!header.startsWith("Bearer ")) {
    return c.json({ error: "Token otorisasi diperlukan" }, 401);
  }
  const token = header.slice(7).trim();
  if (!token) {
    return c.json({ error: "Token otorisasi diperlukan" }, 401);
  }

  const { data, error } = await createSupabase(c.env).auth.getUser(token);
  if (error || !data.user) {
    return c.json({ error: "Token tidak valid atau sesi berakhir" }, 401);
  }

  const email = data.user.email ?? "";
  const metadataName =
    typeof data.user.user_metadata?.display_name === "string"
      ? data.user.user_metadata.display_name
      : "";

  try {
    const profile = await ensureProfile(c.env, data.user.id, email, metadataName);
    c.set("user", profile);
    c.set("token", token);
  } catch (err) {
    const message = err instanceof Error ? err.message : "Gagal memuat profil";
    return c.json({ error: message }, 500);
  }

  await next();
};

const requireAdmin: MiddlewareHandler<{
  Bindings: Bindings;
  Variables: Variables;
}> = async (c, next) => {
  if (c.get("user").role !== "admin") {
    return c.json({ error: "Akses ditolak: khusus admin" }, 403);
  }
  await next();
};

async function verifyCategoryOwnership(
  env: Bindings,
  categoryId: number,
  userId: string
): Promise<{ status: 200 } | { status: 403 | 404 | 500; error: string }> {
  const { data, error } = await createSupabase(env)
    .from("categories")
    .select("id, user_id")
    .eq("id", categoryId)
    .maybeSingle();

  if (error) return { status: 500, error: error.message };
  if (!data) return { status: 404, error: "Kategori tidak ditemukan" };
  if (data.user_id !== userId) {
    return { status: 403, error: "Akses ditolak untuk kategori ini" };
  }
  return { status: 200 };
}

app.get("/health", (c) => c.json({ status: "ok" }));

app.post("/auth/register", async (c) => {
  const body = await c.req.json<{
    email?: string;
    password?: string;
    displayName?: string;
  }>();
  const email = body.email?.trim().toLowerCase() ?? "";
  const password = body.password ?? "";
  const displayName = body.displayName?.trim() ?? "";

  if (!email.includes("@") || !email.includes(".")) {
    return c.json({ error: "Format email tidak valid" }, 400);
  }
  if (password.length < 6) {
    return c.json({ error: "Password minimal 6 karakter" }, 400);
  }
  if (!displayName) {
    return c.json({ error: "Nama tampilan wajib diisi" }, 400);
  }

  const { data: created, error: createError } = await createSupabase(
    c.env
  ).auth.admin.createUser({
    email,
    password,
    email_confirm: true,
    user_metadata: { display_name: displayName }
  });

  if (createError || !created.user) {
    const msg = createError?.message ?? "Gagal membuat akun";
    const lower = msg.toLowerCase();
    if (lower.includes("already") || lower.includes("exists") || lower.includes("registered")) {
      return c.json({ error: "Email sudah terdaftar" }, 409);
    }
    return c.json({ error: msg }, 500);
  }

  const { error: profileError } = await createSupabase(c.env)
    .from("profiles")
    .upsert(
      {
        id: created.user.id,
        email,
        display_name: displayName,
        role: "user",
        created_at: Date.now()
      },
      { onConflict: "id" }
    );

  if (profileError) {
    return c.json({ error: profileError.message }, 500);
  }

  const { data: signedIn, error: signInError } = await createSupabase(
    c.env
  ).auth.signInWithPassword({ email, password });

  if (signInError || !signedIn.session) {
    return c.json({ error: signInError?.message ?? "Gagal membuat sesi login" }, 500);
  }

  const user: AuthUser = {
    id: created.user.id,
    email,
    displayName,
    role: "user"
  };

  return c.json(
    {
      accessToken: signedIn.session.access_token,
      refreshToken: signedIn.session.refresh_token,
      user
    },
    201
  );
});

app.post("/auth/login", async (c) => {
  const body = await c.req.json<{ email?: string; password?: string }>();
  const email = body.email?.trim().toLowerCase() ?? "";
  const password = body.password ?? "";

  if (!email || !password) {
    return c.json({ error: "Email dan password wajib diisi" }, 400);
  }

  const { data, error } = await createSupabase(c.env).auth.signInWithPassword({
    email,
    password
  });

  if (error || !data.session || !data.user) {
    return c.json({ error: "Email atau password salah" }, 401);
  }

  const metadataName =
    typeof data.user.user_metadata?.display_name === "string"
      ? data.user.user_metadata.display_name
      : "";

  try {
    const user = await ensureProfile(c.env, data.user.id, data.user.email ?? email, metadataName);
    return c.json({
      accessToken: data.session.access_token,
      refreshToken: data.session.refresh_token,
      user
    });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Gagal memuat profil";
    return c.json({ error: message }, 500);
  }
});

app.post("/auth/refresh", async (c) => {
  const body = await c.req.json<{ refreshToken?: string }>();
  const refreshToken = body.refreshToken?.trim() ?? "";

  if (!refreshToken) {
    return c.json({ error: "Refresh token wajib diisi" }, 400);
  }

  const { data, error } = await createSupabase(c.env).auth.refreshSession({
    refresh_token: refreshToken
  });

  if (error || !data.session || !data.user) {
    return c.json({ error: "Refresh token tidak valid" }, 401);
  }

  const metadataName =
    typeof data.user.user_metadata?.display_name === "string"
      ? data.user.user_metadata.display_name
      : "";

  try {
    const user = await ensureProfile(c.env, data.user.id, data.user.email ?? "", metadataName);
    return c.json({
      accessToken: data.session.access_token,
      refreshToken: data.session.refresh_token,
      user
    });
  } catch (err) {
    const message = err instanceof Error ? err.message : "Gagal memuat profil";
    return c.json({ error: message }, 500);
  }
});

app.get("/auth/me", requireAuth, (c) => c.json(c.get("user")));

app.post("/auth/logout", requireAuth, async (c) => {
  try {
    await createSupabase(c.env).auth.admin.signOut(c.get("token"));
  } catch {
  }
  return c.json({ loggedOut: true });
});

app.get("/categories", requireAuth, async (c) => {
  const user = c.get("user");
  const { data, error } = await createSupabase(c.env)
    .from("categories")
    .select("id, name")
    .eq("user_id", user.id)
    .order("name", { ascending: true });

  if (error) return c.json({ error: error.message }, 500);
  return c.json(data);
});

app.post("/categories", requireAuth, async (c) => {
  const user = c.get("user");
  const body = await c.req.json<{ name?: string }>();
  const name = body.name?.trim() ?? "";
  if (!name) return c.json({ error: "Nama kategori wajib diisi" }, 400);

  const { data, error } = await createSupabase(c.env)
    .from("categories")
    .insert({ name, user_id: user.id })
    .select("id, name")
    .single();

  if (error) {
    if (error.code === "23505") {
      return c.json({ error: "Kategori sudah ada" }, 409);
    }
    return c.json({ error: error.message }, 500);
  }
  return c.json(data, 201);
});

app.delete("/categories/:id", requireAuth, async (c) => {
  const user = c.get("user");
  const id = parseId(c.req.param("id"));
  if (!id) return c.json({ error: "ID tidak valid" }, 400);

  const ownership = await verifyCategoryOwnership(c.env, id, user.id);
  if (ownership.status !== 200) {
    return c.json({ error: ownership.error }, ownership.status);
  }

  const { error } = await createSupabase(c.env)
    .from("categories")
    .delete()
    .eq("id", id)
    .eq("user_id", user.id);

  if (error) return c.json({ error: error.message }, 500);
  return c.json({ deleted: true });
});

app.get("/tasks", requireAuth, async (c) => {
  const user = c.get("user");
  const onlyNotCompleted = c.req.query("onlyNotCompleted") === "true";
  let query = createSupabase(c.env)
    .from("tasks")
    .select(TASK_SELECT)
    .eq("user_id", user.id)
    .order("created_at", { ascending: false });

  if (onlyNotCompleted) {
    query = query.eq("completed", false);
  }

  const { data, error } = await query;
  if (error) return c.json({ error: error.message }, 500);

  const rows = (data ?? []) as unknown as TaskRow[];
  return c.json(rows.map(mapTask));
});

app.post("/tasks", requireAuth, async (c) => {
  const user = c.get("user");
  const body = await c.req.json<{
    name?: string;
    description?: string;
    categoryId?: number | null;
  }>();
  const name = body.name?.trim() ?? "";
  if (!name) return c.json({ error: "Judul tugas wajib diisi" }, 400);

  let categoryId: number | null = null;
  if (body.categoryId !== undefined && body.categoryId !== null) {
    const parsedCatId = Number(body.categoryId);
    if (!Number.isInteger(parsedCatId) || parsedCatId <= 0) {
      return c.json({ error: "categoryId tidak valid" }, 400);
    }
    const ownership = await verifyCategoryOwnership(c.env, parsedCatId, user.id);
    if (ownership.status !== 200) {
      return c.json({ error: ownership.error }, ownership.status);
    }
    categoryId = parsedCatId;
  }

  const { data, error } = await createSupabase(c.env)
    .from("tasks")
    .insert({
      user_id: user.id,
      name,
      description: body.description?.trim() ?? "",
      category_id: categoryId,
      completed: false,
      created_at: Date.now()
    })
    .select(TASK_SELECT)
    .single();

  if (error) return c.json({ error: error.message }, 500);
  return c.json(mapTask(data as unknown as TaskRow), 201);
});

app.put("/tasks/:id", requireAuth, async (c) => {
  const user = c.get("user");
  const id = parseId(c.req.param("id"));
  if (!id) return c.json({ error: "ID tidak valid" }, 400);

  const { data: existing, error: existingError } = await createSupabase(c.env)
    .from("tasks")
    .select("id, user_id")
    .eq("id", id)
    .maybeSingle();

  if (existingError) return c.json({ error: existingError.message }, 500);
  if (!existing) return c.json({ error: "Tugas tidak ditemukan" }, 404);
  if (existing.user_id !== user.id) {
    return c.json({ error: "Akses ditolak untuk tugas ini" }, 403);
  }

  const body = await c.req.json<{
    name?: string;
    description?: string;
    completed?: boolean;
    categoryId?: number | null;
  }>();

  const patch: Record<string, unknown> = {};
  if (body.name !== undefined) {
    const trimmed = body.name.trim();
    if (!trimmed) return c.json({ error: "Judul tugas wajib diisi" }, 400);
    patch.name = trimmed;
  }
  if (body.description !== undefined) patch.description = body.description.trim();
  if (body.completed !== undefined) patch.completed = body.completed;
  if (body.categoryId !== undefined) {
    if (body.categoryId === null) {
      patch.category_id = null;
    } else {
      const parsedCatId = Number(body.categoryId);
      if (!Number.isInteger(parsedCatId) || parsedCatId <= 0) {
        return c.json({ error: "categoryId tidak valid" }, 400);
      }
      const ownership = await verifyCategoryOwnership(c.env, parsedCatId, user.id);
      if (ownership.status !== 200) {
        return c.json({ error: ownership.error }, ownership.status);
      }
      patch.category_id = parsedCatId;
    }
  }

  const { data, error } = await createSupabase(c.env)
    .from("tasks")
    .update(patch)
    .eq("id", id)
    .eq("user_id", user.id)
    .select(TASK_SELECT)
    .single();

  if (error) return c.json({ error: error.message }, 500);
  return c.json(mapTask(data as unknown as TaskRow));
});

app.delete("/tasks/:id", requireAuth, async (c) => {
  const user = c.get("user");
  const id = parseId(c.req.param("id"));
  if (!id) return c.json({ error: "ID tidak valid" }, 400);

  const { data: existing, error: existingError } = await createSupabase(c.env)
    .from("tasks")
    .select("id, user_id")
    .eq("id", id)
    .maybeSingle();

  if (existingError) return c.json({ error: existingError.message }, 500);
  if (!existing) return c.json({ error: "Tugas tidak ditemukan" }, 404);
  if (existing.user_id !== user.id) {
    return c.json({ error: "Akses ditolak untuk tugas ini" }, 403);
  }

  const { error } = await createSupabase(c.env)
    .from("tasks")
    .delete()
    .eq("id", id)
    .eq("user_id", user.id);

  if (error) return c.json({ error: error.message }, 500);
  return c.json({ deleted: true });
});

app.post("/tasks/:taskId/subtasks", requireAuth, async (c) => {
  const user = c.get("user");
  const taskId = parseId(c.req.param("taskId"));
  if (!taskId) return c.json({ error: "taskId tidak valid" }, 400);

  const { data: parent, error: parentError } = await createSupabase(c.env)
    .from("tasks")
    .select("id, user_id")
    .eq("id", taskId)
    .maybeSingle();

  if (parentError) return c.json({ error: parentError.message }, 500);
  if (!parent) return c.json({ error: "Tugas tidak ditemukan" }, 404);
  if (parent.user_id !== user.id) {
    return c.json({ error: "Akses ditolak untuk tugas ini" }, 403);
  }

  const body = await c.req.json<{ title?: string }>();
  const title = body.title?.trim() ?? "";
  if (!title) return c.json({ error: "Subtugas wajib diisi" }, 400);

  const { data, error } = await createSupabase(c.env)
    .from("subtasks")
    .insert({ task_id: taskId, title, completed: false })
    .select("id, task_id, title, completed")
    .single();

  if (error) return c.json({ error: error.message }, 500);
  return c.json(
    {
      id: data.id,
      taskId: data.task_id,
      title: data.title,
      completed: data.completed
    },
    201
  );
});

app.put("/subtasks/:id", requireAuth, async (c) => {
  const user = c.get("user");
  const id = parseId(c.req.param("id"));
  if (!id) return c.json({ error: "ID tidak valid" }, 400);

  const { data: existing, error: existingError } = await createSupabase(c.env)
    .from("subtasks")
    .select("id, task_id, tasks(user_id)")
    .eq("id", id)
    .maybeSingle();

  if (existingError) return c.json({ error: existingError.message }, 500);
  if (!existing) return c.json({ error: "Subtugas tidak ditemukan" }, 404);

  const ownerId = getTaskOwnerId(existing as unknown as SubtaskOwnerRow);
  if (ownerId !== user.id) {
    return c.json({ error: "Akses ditolak untuk subtugas ini" }, 403);
  }

  const body = await c.req.json<{ title?: string; completed?: boolean }>();
  const patch: Record<string, unknown> = {};
  if (body.title !== undefined) {
    const trimmed = body.title.trim();
    if (!trimmed) return c.json({ error: "Subtugas wajib diisi" }, 400);
    patch.title = trimmed;
  }
  if (body.completed !== undefined) patch.completed = body.completed;

  const { data, error } = await createSupabase(c.env)
    .from("subtasks")
    .update(patch)
    .eq("id", id)
    .select("id, task_id, title, completed")
    .single();

  if (error) return c.json({ error: error.message }, 500);
  return c.json({
    id: data.id,
    taskId: data.task_id,
    title: data.title,
    completed: data.completed
  });
});

app.delete("/subtasks/:id", requireAuth, async (c) => {
  const user = c.get("user");
  const id = parseId(c.req.param("id"));
  if (!id) return c.json({ error: "ID tidak valid" }, 400);

  const { data: existing, error: existingError } = await createSupabase(c.env)
    .from("subtasks")
    .select("id, task_id, tasks(user_id)")
    .eq("id", id)
    .maybeSingle();

  if (existingError) return c.json({ error: existingError.message }, 500);
  if (!existing) return c.json({ error: "Subtugas tidak ditemukan" }, 404);

  const ownerId = getTaskOwnerId(existing as unknown as SubtaskOwnerRow);
  if (ownerId !== user.id) {
    return c.json({ error: "Akses ditolak untuk subtugas ini" }, 403);
  }

  const { error } = await createSupabase(c.env)
    .from("subtasks")
    .delete()
    .eq("id", id);

  if (error) return c.json({ error: error.message }, 500);
  return c.json({ deleted: true });
});

app.get("/admin/overview", requireAuth, requireAdmin, async (c) => {
  const [usersRes, categoriesRes, tasksRes, completedRes] = await Promise.all([
    createSupabase(c.env).from("profiles").select("id", { count: "exact", head: true }),
    createSupabase(c.env).from("categories").select("id", { count: "exact", head: true }),
    createSupabase(c.env).from("tasks").select("id", { count: "exact", head: true }),
    createSupabase(c.env)
      .from("tasks")
      .select("id", { count: "exact", head: true })
      .eq("completed", true)
  ]);

  const firstError =
    usersRes.error ?? categoriesRes.error ?? tasksRes.error ?? completedRes.error;
  if (firstError) return c.json({ error: firstError.message }, 500);

  return c.json({
    totalUsers: usersRes.count ?? 0,
    totalCategories: categoriesRes.count ?? 0,
    totalTasks: tasksRes.count ?? 0,
    totalCompletedTasks: completedRes.count ?? 0
  });
});

app.get("/admin/users", requireAuth, requireAdmin, async (c) => {
  const { data, error } = await createSupabase(c.env)
    .from("profiles")
    .select("id, email, display_name, role, created_at")
    .order("created_at", { ascending: false });

  if (error) return c.json({ error: error.message }, 500);

  const rows = (data ?? []) as ProfileRow[];
  return c.json(
    rows.map((row) => ({
      id: row.id,
      email: row.email,
      displayName: row.display_name,
      role: row.role === "admin" ? "admin" : "user",
      createdAt: row.created_at
    }))
  );
});

export default app;
