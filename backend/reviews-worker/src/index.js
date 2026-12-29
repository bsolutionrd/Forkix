const MAX_COMMENT = 280;
const WINDOW_SEC = 60;
const MAX_HITS = 8;

function json(data, status = 200, origin = "*") {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "access-control-allow-origin": origin,
      "access-control-allow-methods": "GET,POST,OPTIONS",
      "access-control-allow-headers": "content-type,accept",
    },
  });
}

function cleanId(value) {
  return String(value || "")
    .trim()
    .slice(0, 120);
}

function validDeviceId(value) {
  return /^[A-Za-z0-9._:-]{8,80}$/.test(value);
}

async function hitRateLimit(db, deviceId, nowSec, windowSec, maxHits) {
  const windowStart = nowSec - (nowSec % windowSec);
  const row = await db
    .prepare("SELECT hits FROM rate_limits WHERE device_id = ? AND window_start = ?")
    .bind(deviceId, windowStart)
    .first();
  const hits = (row && row.hits) || 0;
  if (hits >= maxHits) return false;
  await db
    .prepare(
      `INSERT INTO rate_limits (device_id, window_start, hits) VALUES (?, ?, 1)
       ON CONFLICT(device_id, window_start) DO UPDATE SET hits = hits + 1`,
    )
    .bind(deviceId, windowStart)
    .run();
  return true;
}

async function reviewsForApp(db, appId) {
  const list = await db
    .prepare(
      "SELECT id, app_id as appId, stars, comment, created_at as createdAt FROM reviews WHERE app_id = ? ORDER BY created_at DESC LIMIT 100",
    )
    .bind(appId)
    .all();
  const agg = await db
    .prepare("SELECT AVG(stars) as average, COUNT(*) as count FROM reviews WHERE app_id = ?")
    .bind(appId)
    .first();
  return {
    appId,
    average: Number(agg?.average || 0),
    count: Number(agg?.count || 0),
    reviews: list.results || [],
  };
}

export default {
  async fetch(request, env) {
    const origin = env.ALLOWED_ORIGIN || "*";
    if (request.method === "OPTIONS") {
      return json({ ok: true }, 204, origin);
    }

    const url = new URL(request.url);
    const maxComment = Number(env.MAX_COMMENT_LENGTH || MAX_COMMENT);
    const windowSec = Number(env.RATE_LIMIT_WINDOW_SEC || WINDOW_SEC);
    const maxHits = Number(env.RATE_LIMIT_MAX_HITS || MAX_HITS);

    try {
      if (request.method === "GET" && url.pathname.startsWith("/reviews/")) {
        const appId = cleanId(decodeURIComponent(url.pathname.slice("/reviews/".length)));
        if (!appId) return json({ error: "appId requerido" }, 400, origin);
        return json(await reviewsForApp(env.DB, appId), 200, origin);
      }

      if (request.method === "GET" && url.pathname === "/ratings") {
        const ids = String(url.searchParams.get("ids") || "")
          .split(",")
          .map((id) => cleanId(decodeURIComponent(id)))
          .filter(Boolean)
          .slice(0, 80);
        if (ids.length === 0) return json({ ratings: [] }, 200, origin);
        const placeholders = ids.map(() => "?").join(",");
        const rows = await env.DB.prepare(
          `SELECT app_id as appId, AVG(stars) as average, COUNT(*) as count
           FROM reviews WHERE app_id IN (${placeholders}) GROUP BY app_id`,
        )
          .bind(...ids)
          .all();
        const byId = new Map((rows.results || []).map((row) => [row.appId, row]));
        const ratings = ids.map((appId) => ({
          appId,
          average: Number(byId.get(appId)?.average || 0),
          count: Number(byId.get(appId)?.count || 0),
        }));
        return json({ ratings }, 200, origin);
      }

      if (request.method === "POST" && url.pathname === "/reviews") {
        const body = await request.json().catch(() => null);
        if (!body || typeof body !== "object") {
          return json({ error: "JSON no válido" }, 400, origin);
        }
        const appId = cleanId(body.appId);
        const deviceId = cleanId(body.deviceId);
        const stars = Number(body.stars);
        const comment = String(body.comment || "").trim();
        if (!appId) return json({ error: "appId requerido" }, 400, origin);
        if (!validDeviceId(deviceId)) return json({ error: "deviceId no válido" }, 400, origin);
        if (!Number.isInteger(stars) || stars < 1 || stars > 5) {
          return json({ error: "stars debe estar entre 1 y 5" }, 400, origin);
        }
        if (comment.length > maxComment) {
          return json({ error: `El comentario supera ${maxComment} caracteres` }, 400, origin);
        }

        const ip = request.headers.get("cf-connecting-ip") || deviceId;
        const allowed = await hitRateLimit(env.DB, `${deviceId}:${ip}`, Math.floor(Date.now() / 1000), windowSec, maxHits);
        if (!allowed) return json({ error: "Demasiadas solicitudes" }, 429, origin);

        const existing = await env.DB.prepare(
          "SELECT id FROM reviews WHERE app_id = ? AND device_id = ?",
        )
          .bind(appId, deviceId)
          .first();
        if (existing) {
          return json({ error: "Ya enviaste una reseña para esta app" }, 409, origin);
        }

        const id = crypto.randomUUID();
        await env.DB.prepare(
          "INSERT INTO reviews (id, app_id, device_id, stars, comment, created_at) VALUES (?, ?, ?, ?, ?, ?)",
        )
          .bind(id, appId, deviceId, stars, comment, Date.now())
          .run();
        return json({ ok: true, id }, 201, origin);
      }

      return json({ error: "No encontrado" }, 404, origin);
    } catch (error) {
      return json({ error: "Error interno" }, 500, origin);
    }
  },
};
