# HyperDialer Liquid Glass (LSPosed Module)

موديول **LSPosed / Vector** آمن 100% ضد الـ Bootloop بيحوّل لوحة أرقام تطبيق اتصال شاومي (**HyperOS 4 — `com.android.contacts` v18.30.xx**) لستايل **iOS 26/27 Liquid Glass**.

## ليه آمن 100% ضد الـ Bootloop؟
- **Scope محصور فقط في `com.android.contacts`** (ممنوع يلمس `System Framework` أو `SystemUI`).
- ما بيعدلش أي ملف في `/system` أو `/product`.
- كل الـ Hooks محمية بـ `runCatching` عشان لو شاومي نزلّت تحديث جديد لتطبيق الاتصال الموديول ما يعملش Crash.
- **بدون أيقونة على الشاشة الرئيسية** — بتتحكم فيه مباشرة من **Vector**.

## إزاي تبني الـ APK في دقيقة؟
### الطريقة الأولى: GitHub Actions (الأسرع)
1. ارفع محتويات المشروع على Repo جديد في GitHub.
2. افتح تبويب **Actions** → هتلاقي **Build HyperDialer Liquid Glass APK** اشتغل تلقائي.
3. بعد ~60 ثانية نزّل ملف `HyperDialerGlass-APK` من قسم **Artifacts**.

### الطريقة الثانية: GitLab CI
1. ارفع المشروع على GitLab.
2. الـ Pipeline (`.gitlab-ci.yml`) هيبني الـ APK تلقائي وهتلاقيه في **Build → Jobs → Download Artifacts**.

## التفعيل في Vector (LSPosed)
1. ثبّت الـ APK على الموبايل.
2. افتح **Vector** → **Modules** → فعّل **HyperDialer Liquid Glass**.
3. اتأكد إن الـ Scope متعلم على **Contacts and dialer (`com.android.contacts`) فقط**.
4. اعمل **Force Stop** لتطبيق الهاتف (`com.android.contacts`) وافتحه تاني — مش محتاج حتى Reboot!
