# Security and privacy

The public preview uses a test signing certificate on Android and an unsigned installer on Windows. Use a test environment and non-sensitive text. Do not bypass device security controls. Check downloaded files against [SHA256SUMS.txt](SHA256SUMS.txt) with `Get-FileHash -Algorithm SHA256 <file>` or `sha256sum -c SHA256SUMS.txt`.

A keyboard can see what you type. Android stores settings and can retain clipboard history locally. Import packs only from sources you trust. A checksum cannot establish who supplied a pack. On Windows, check the focused app before inserting. Clipboard history or sync settings may retain copied text outside MahaKey.

Report vulnerabilities through **Security → Report a vulnerability** if available, or use the maintainer's published private contact channel. If neither is available, open a public issue requesting a private contact without exploit details. Never post real dictation, personal data, keys or full logs.

## امنیت و حریم خصوصی

در نسخهٔ آزمایشی از متن غیرشخصی استفاده کنید. قبل از درج، برنامهٔ مقصد را بررسی کنید. تاریخچه یا همگام‌سازی کلیپ‌بورد می‌تواند متن کپی‌شده را نگه دارد. بستهٔ زبان را فقط از منبع قابل‌اعتماد بگیرید. اگر گزارش محرمانه در بخش امنیت فعال است، از آن استفاده کنید. در غیر این صورت برای ارتباط خصوصی درخواست بدهید و جزئیات آسیب‌پذیری، صدای واقعی یا اطلاعات شخصی را عمومی نکنید.
