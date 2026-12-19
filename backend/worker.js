// RAIS NOVA AI — Groq free-tier proxy for Cloudflare Workers.
// Required Secrets: GROQ_API_KEY, NOVA_ACCESS_TOKEN
// Optional Variables: AI_MODEL (default openai/gpt-oss-20b)
export default {
  async fetch(request, env) {
    const cors = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "POST, OPTIONS, GET",
      "Access-Control-Allow-Headers": "Content-Type, Authorization",
    };
    const path = new URL(request.url).pathname;
    if (request.method === "OPTIONS") return new Response(null, { headers: cors });
    if (path === "/" && request.method === "GET")
      return json({ service: "RAIS NOVA AI", status: "online", endpoint: "POST /chat" }, 200, cors);
    if (path !== "/chat") return json({ error: "Not found" }, 404, cors);
    if (request.method !== "POST") return json({ error: "Method not allowed" }, 405, cors);
    if (!env.GROQ_API_KEY || !env.NOVA_ACCESS_TOKEN)
      return json({ error: "سرور هنوز تنظیم نشده است. Secrets را اضافه کن." }, 503, cors);
    const auth = request.headers.get("Authorization") || "";
    if (auth !== `Bearer ${env.NOVA_ACCESS_TOKEN}`)
      return json({ error: "رمز دسترسی نادرست است." }, 401, cors);

    let input;
    try { input = await request.json(); }
    catch { return json({ error: "درخواست نامعتبر است." }, 400, cors); }
    if (!Array.isArray(input.messages) || input.messages.length < 1)
      return json({ error: "پیام خالی است." }, 400, cors);

    const messages = input.messages.slice(-20).map((m, i) => ({
      role: ["system", "user", "assistant"].includes(m.role) ? m.role : "user",
      content: String(m.content || "").slice(0, 12000)
    }));
    if (!messages.some(m => m.role === "user"))
      return json({ error: "پیام کاربر موجود نیست." }, 400, cors);

    try {
      const upstream = await fetch("https://api.groq.com/openai/v1/chat/completions", {
        method: "POST",
        headers: {
          "Authorization": `Bearer ${env.GROQ_API_KEY}`,
          "Content-Type": "application/json"
        },
        body: JSON.stringify({
          model: env.AI_MODEL || "openai/gpt-oss-20b",
          messages,
          temperature: 0.7,
          max_tokens: 1200
        })
      });
      const data = await upstream.json();
      if (!upstream.ok) {
        const msg = data?.error?.message || `Groq error (${upstream.status})`;
        return json({ error: msg }, upstream.status === 429 ? 429 : 502, cors);
      }
      const reply = data.choices?.[0]?.message?.content;
      if (!reply) return json({ error: "پاسخ خالی از هوش مصنوعی دریافت شد." }, 502, cors);
      return json({ reply }, 200, cors);
    } catch {
      return json({ error: "ارتباط با ارائه‌دهنده هوش مصنوعی برقرار نشد." }, 502, cors);
    }
  }
};
function json(data, status, headers = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { ...headers, "Content-Type": "application/json; charset=utf-8" }
  });
}
