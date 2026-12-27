# تفعيل إشعارات الدفع (FCM) عند إغلاق التطبيق

تم تجهيز التطبيق وقواعد Firestore ووظائف الخادم (Cloud Functions v2) بالكامل للإشعارات الفورية للرسائل والمكالمات.

## المتطلبات
- ترقية مشروع Firebase (`gen-lang-client-0507740306`) إلى خطة **Blaze** (مطلوبة لنشر Cloud Functions، مع حصة مجانية شهرية كبيرة).
- تثبيت Node.js 20 و Firebase CLI (`npm install -g firebase-tools`).

## خطوات النشر
1. تسجيل الدخول واختيار المشروع:
   ```bash
   firebase login
   firebase use gen-lang-client-0507740306
   ```
2. تثبيت حزم الوظائف:
   ```bash
   cd functions
   npm install
   cd ..
   ```
3. نشر الوظائف (تربط تلقائياً بقاعدة البيانات `ai-studio-android-adios-43065cd9-b7ed-45ea-aee3-f7d99d08ac62`):
   ```bash
   firebase deploy --only functions
   ```
4. التأكد من نجاح النشر:
   ```bash
   firebase functions:log
   ```

## ملاحظات الأمان والأداء
- يتم حفظ توكن كل جهاز تحت `users/{userId}/fcm_tokens/{tokenId}` بصلاحية مالك الحساب فقط، ولا يستطيع أي مستخدم آخر قراءته.
- عند تسجيل الخروج يتم حذف توكن الجهاز تلقائياً لإيقاف وصول المكالمات والرسائل إليه.
- يتم إرسال المكالمات كرسائل عالية الأولوية (`type: CALL`) لإيقاظ التطبيق وإصدار رنين القناة المستقلة، وعند انتهاء المكالمة أو رفضها يتم إرسال `CALL_CANCEL` لإيقاف الإشعار فوراً.
