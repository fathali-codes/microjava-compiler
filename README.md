# کامپایلر MicroJava (پروژه‌ی امتیازی درس کامپایلر)

پیاده‌سازی کامل یک کامپایلر برای زبان **MicroJava** (نسخه‌ی ساده‌شده‌ی جاوا)، با زبان **Java**.
خروجی کامپایلر بایت‌کد ماشین مجازی MicroJava است (فایل `.obj`) و با `MJ.Run` اجرا می‌شود.

مرجع: ضمیمه‌های A و B کتاب *Compiler Construction: Fundamentals and Applications* (H. Mössenböck, Springer 2024).

## وضعیت پروژه

| مرحله | موضوع | وضعیت |
|---|---|---|
| ۰ | راه‌اندازی، مستندسازی، ماشین مجازی | ✅ انجام شد |
| ۱ | اسکنر (Scanner, Token) | ✅ انجام شد |
| ۲ | پارسر (بررسی ساختار) | ✅ انجام شد |
| ۳ | جدول نمادها و چک‌های معنایی | ✅ انجام شد |
| ۴ | تولید کد | ✅ انجام شد |
| ۵ | اتصال به VM و تست‌های بزرگ‌تر | ⬜ |
| ۶ | تست نهایی و مستندات نهایی | ⬜ |

هر مرحله‌ی تمام‌شده یک tag در Git دارد (مثلاً `stage-0-setup`).

## ساختار پوشه‌ها

```
MJ/             کد کامپایلر (package MJ) + ماشین مجازی Run.java
tests/          برنامه‌های MicroJava برای تست
docs/           تصمیم‌ها (decisions.md) و دفترچه‌ی کار (journal.md)
THIRD_PARTY.md  فهرست کدها و فایل‌های برداشته‌شده از منابع بیرونی
```

## ساخت و اجرا

```
javac MJ/*.java
java MJ.Compiler tests/sample.mj      (از مرحله‌ی ۴ به بعد)
java MJ.Run tests/sample.obj
```

نیازمندی: JDK 21.

## مستندات

- `docs/decisions.md` — چه تصمیم‌هایی گرفتم و چرا
- `docs/journal.md` — دفترچه‌ی کار، به ترتیب زمان
- `THIRD_PARTY.md` — چه چیزهایی از بیرون آمده

## منابع و ابزارهای کمکی

- کتاب و اسلایدها و کد مرجع: https://ssw.jku.at/CompilerBook/
- دستیار هوش مصنوعی (Claude) برای توضیح مفاهیم، راهنمایی مرحله‌به‌مرحله و بررسی ایده‌ها.
  کدی که در `MJ/` نوشته شده را خودم می‌نویسم و می‌فهمم؛ هر بخش بیرونی در `THIRD_PARTY.md` ثبت می‌شود.

## اجرای تست‌ها

    bash tests/run-scanner-tests.sh     اسکنر
    bash tests/run-parser-tests.sh      پارسر (ساختار)
    bash tests/run-tab-tests.sh         جدول نمادها
    bash tests/run-semantic-tests.sh    تحلیل معنایی (تعریف‌ها و نوع‌ها)

هر اسکریپت خروجی را با فایل‌های `tests/expected/` مقایسه می‌کند؛ با `--update` مرجع دوباره ساخته می‌شود (فقط پس از چک دستی).

## کامپایل و اجرای یک برنامه

    javac MJ/*.java
    java MJ.Compiler tests/sample.mj           ساخت فایل tests/sample.obj
    java MJ.Compiler tests/sample.mj -decode   چاپ دستورهای تولیدشده
    java MJ.Run tests/sample.obj               اجرا روی ماشین مجازی

دو مجموعه‌ی تست دیگر: `bash tests/run-code-tests.sh` (بافر کد) و `bash tests/run-gen-tests.sh` (تولید کد، ۱۴ برنامه).
