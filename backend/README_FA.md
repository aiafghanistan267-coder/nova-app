# راه‌اندازی اتصال Groq برای RAIS NOVA AI

این Worker واسطه امن است؛ کلید Groq داخل اپ اندروید قرار نمی‌گیرد.

1. حساب Groq را در https://console.groq.com بساز و API Key ایجاد کن.
2. Cloudflare Workers یک Worker بساز و کد `worker.js` را داخل آن قرار بده.
3. در Settings > Variables and Secrets این دو Secret را اضافه کن:
   - `GROQ_API_KEY`
   - `NOVA_ACCESS_TOKEN` (رمز طولانی و محرمانه خودت)
4. Variable اختیاری `AI_MODEL` را روی `openai/gpt-oss-20b` تنظیم کن.
5. Deploy بزن.
6. URL Worker و رمز `NOVA_ACCESS_TOKEN` را در تنظیمات اپ وارد کن.

نکته: Groq Free سهمیه دارد و دسترسی ساخت حساب از افغانستان باید هنگام ثبت‌نام بررسی شود. کلید API را در اپ، GitHub یا چت قرار نده.
