# Foodox Android App (Kotlin + Jetpack Compose + Firebase)

यह वीडियो से प्रेरित शुरुआती runnable Android Studio project है। इसमें Welcome, Phone OTP login, Home/Menu, Cart, Checkout, Order success, Orders, Offers, Profile, Addresses, Payment methods, About और Terms screens हैं।

## आवश्यकताएँ
- Android Studio Ladybug या नया
- JDK 17
- Android SDK 35
- इंटरनेट
- Firebase project

## Firebase सेटअप
1. https://console.firebase.google.com/ पर नया Firebase project बनाएँ।
2. Android app जोड़ें। Package name **com.foodox.app** रखें।
3. Firebase Console से `google-services.json` डाउनलोड करें और `app/` फ़ोल्डर में रखें।
4. Authentication → Sign-in method → Phone को Enable करें।
5. Firestore Database बनाएँ।
6. Android Studio में प्रोजेक्ट खोलकर Gradle Sync करें और Run करें।
7. Phone OTP के लिए Firebase Console में SHA-1 और SHA-256 fingerprints जोड़ें। परीक्षण के लिए Firebase Authentication में test phone numbers भी सेट कर सकते हैं।

## Firestore collections

### `menu` documents
हर document में ये fields रखें:
- `name` (string)
- `description` (string)
- `price` (number)
- `emoji` (string)
- `category` (string)

उदाहरण:
```json
{
  "name": "Cheese Pizza",
  "description": "Classic cheese, fresh herbs",
  "price": 199,
  "emoji": "🍕",
  "category": "Pizza"
}
```

### `orders`
ऐप checkout पर `orders` collection में order document बनाता है। Fields: `uid`, `items`, `total`, `address`, `paymentMethod`, `status`, `createdAt`.

## Firestore Rules (starter example)
इन्हें production में बिना समीक्षा के deploy न करें। Menu read public, order read/write authenticated user तक सीमित रखें:
```javascript
rules_version = '2';
service cloud.firestore {
  match /databases/{database}/documents {
    match /menu/{item} {
      allow read: if true;
      allow write: if false;
    }
    match /orders/{orderId} {
      allow create: if request.auth != null
        && request.resource.data.uid == request.auth.uid;
      allow read: if request.auth != null
        && resource.data.uid == request.auth.uid;
      allow update, delete: if false;
    }
  }
}
```
ध्यान दें: यह starter ruleset है; वास्तविक production app के लिए validation, App Check, rate limiting और server-side order total verification जोड़ें।

## महत्वपूर्ण सीमाएँ
- Cart इस starter version में app memory में रहता है; ऐप बंद करने पर cart reset होगा।
- Checkout order को Firestore में save करता है।
- UPI/Card/Net Banking/Wallet अभी selectable demo options हैं, असली payment processing नहीं। असली भुगतान के लिए Razorpay/अन्य gateway और server-side verification जोड़ना होगा।
- Restaurant discovery, live delivery tracking, push notifications, admin panel, coupon validation और delivery partner workflow इस starter में शामिल नहीं हैं।
- Logo और food artwork फिलहाल emoji/placeholders हैं; वीडियो के original assets उपलब्ध नहीं कराए गए हैं।

## Build
Android Studio में Open → इस folder को चुनें → Sync Project with Gradle Files → Run।
