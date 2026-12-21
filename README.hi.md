<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Android मीडिया प्लेयर शेल · अपने स्रोत · TV और मोबाइल</b></p>

<p align="center">TVBox API · लाइव TV / EPG · ऑफ़लाइन डाउनलोड · सबटाइटल · mpv इंजन · LAN रिमोट</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.4-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <a href="README.en.md">English</a> | <a href="README.zh-Hant.md">繁體中文</a> | <a href="README.fr.md">Français</a> | <a href="README.de.md">Deutsch</a> | <a href="README.es.md">Español</a> | <a href="README.pt.md">Português</a> | <a href="README.ja.md">日本語</a> | <a href="README.ko.md">한국어</a> | <a href="README.ru.md">Русский</a> | <b>हिन्दी</b>
</p>

---

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="112" alt="TVbox OS">
</p>

<h1 align="center">TVbox OS</h1>

<p align="center"><b>Android मीडिया प्लेयर शेल · अपने स्रोत · TV और मोबाइल</b></p>

<p align="center">TVBox API · लाइव TV / EPG · ऑफ़लाइन डाउनलोड · सबटाइटल · mpv इंजन · LAN रिमोट</p>

<p align="center">
  <img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="license">
  <img src="https://img.shields.io/badge/platform-Android%208.0%2B-green.svg" alt="platform">
  <img src="https://img.shields.io/badge/version-1.7.4-orange.svg" alt="version">
  <img src="https://img.shields.io/badge/build-GitHub%20Actions-4c4c4c.svg" alt="build">
</p>

<p align="center">
  <a href="README.md">简体中文</a> | <a href="README.en.md">English</a> | <a href="README.zh-Hant.md">繁體中文</a> | <a href="README.fr.md">Français</a> | <a href="README.de.md">Deutsch</a> | <a href="README.es.md">Español</a> | <a href="README.pt.md">Português</a> | <a href="README.ja.md">日本語</a> | <a href="README.ko.md">한국어</a> | <a href="README.ru.md">Русский</a> | <b>हिन्दी</b>
</p>

---

 TVbox OS

[简体中文](README.md) | [English](README.en.md) | [繁體中文](README.zh-Hant.md) | [Français](README.fr.md) | [Deutsch](README.de.md) | [Español](README.es.md) | [Português](README.pt.md) | [日本語](README.ja.md) | [한국어](README.ko.md) | [Русский](README.ru.md) | हिन्दी

Kotlin + Jetpack Compose में लिखा गया Android मीडिया प्लेयर शेल — एक ही कोडबेस से **TV संस्करण** और **मोबाइल संस्करण** दोनों बनते हैं।

यह केवल प्लेबैक क्षमता देता है; कोई वीडियो सामग्री, लाइव स्रोत या API पता इसमें शामिल या अनुशंसित नहीं है। आपके द्वारा आयात किए गए TVBox API / m3u के बाद ही सामग्री दिखाई देती है।

वेबसाइट और डाउनलोड: https://looomix.github.io/TVboxOS/ ｜ वर्तमान संस्करण 1.7.4 ｜ MIT लाइसेंस

## विशेषताएँ

- **API**: TVBox सिंगल/मल्टी-रिपॉज़िटरी JSON (`urls`), समानांतर लोडिंग (अधिकतम 24), व्हाइटलिस्ट जाँच, विफलता पर पिछले कैश पर वापसी, पेस्ट या LAN QR कोड से आयात, पहले लॉन्च पर दिन में एक बार मौन अपडेट।
- **होम और ब्राउज़िंग**: Hero, «देखना जारी रखें», साइट ग्रिड, साइट पिन/छिपाना, प्रति-साइट विफलता गिनती, श्रेणियों में पेजिंग, पूरा विवरण पृष्ठ (पोस्टर, रेटिंग, वर्ष/क्षेत्र, कथा, स्रोत, एपिसोड पेजिंग)।
- **खोज**: कई साइटों पर समानांतर खोज (अधिकतम 32), सामान्यीकृत शीर्षक से मर्ज और डुप्लिकेट हटाना, अंतिम 20 खोज इतिहास।
- **प्लेयर**: Media3 ExoPlayer (HLS / DASH / RTMP) और mpv इंजन (RTSP, 16 KB पेज डिवाइस पर RTMP, बिटमैप सबटाइटल), साइट + शीर्षक + स्रोत + एपिसोड से सटीक पुनरारंभ, त्रुटि वर्ग के अनुसार रिकवरी, गति 0.75x–2x (साइट अनुसार याद), चार स्क्रीन मोड, रिमोट/कीबोर्ड/टच जेस्चर, ऑडियो ट्रैक, इंट्रो/आउट्रो ऑटो-स्किप, 5 सेकंड बाद अगला एपिसोड, स्टार्टअप और बफ़र वॉचडॉग, लाइव कैच-अप।
- **सबटाइटल**: बाहरी srt / ass / vtt (UTF-8 फिर GBK), समान नाम की फ़ाइल का स्वतः पता लगाना, आकार 12–44 sp, देरी ±60 सेकंड; PGS / VobSub बिटमैप सबटाइटल mpv से।
- **लाइव TV और गाइड**: m3u / m3u8 / txt, समूह, पसंदीदा, समानांतर स्पीड टेस्ट, विलंब के अनुसार क्रम, अंकों से चैनल चुनना, दो बफ़र प्रोफ़ाइल, XMLTV ग्रिड (आज और कल, प्रति दिन 8 पृष्ठ × 3 घंटे)।
- **पिक्चर-इन-पिक्चर**: फ़ोन (Android 8+) पर चलाते समय बैक दबाने से 16:9 सिस्टम विंडो खुलती है।
- **पसंदीदा, इतिहास, डेटा**: «देख रहे हैं / पूर्ण / छोड़ा» समूह, 60 इतिहास प्रविष्टियाँ, JSON बैकअप, CSV / Markdown निर्यात, इमेज कैश साफ़ करना।
- **फ़ोन से TV कॉन्फ़िगर करें**: पोर्ट 8899 पर वेब पेज और QR कोड; फ़ोन से API URL भेजें, खोज शब्द दूर से टाइप करें और रिमोट की तरह उपयोग करें। सत्र 5 मिनट में समाप्त।
- **सेटिंग्स**: API, लाइव स्रोत, EPG, User-Agent, थीम (डार्क / लाइट / सिस्टम), **भाषा: सिस्टम का अनुसरण + 11 भाषाएँ (English, 简体中文, 繁體中文, Français, Deutsch, Español, Português, 日本語, 한국어, Русский, हिन्दी)**, ड्रॉपडाउन से चुनें, तुरंत लागू और याद रहती है; प्लेबैक और होम, साइट प्रबंधन, बैकअप, स्थिति, स्टोरेज, ऐप के बारे में।
- **गोपनीयता**: इतिहास, पसंदीदा, सेटिंग्स और क्रैश लॉग केवल डिवाइस पर; कोई एनालिटिक्स या विज्ञापन SDK नहीं; संपर्क/स्थान/स्टोरेज अनुमतियाँ नहीं मांगी जातीं।

## सीमाएँ

- JS / JAR क्रॉलर साइटें (`type=3`) और WebView स्निफ़िंग (`parse type=0`) समर्थित नहीं हैं।
- mpv के लिए Android 8.0+ और पूर्ण ABI आवश्यक है; अन्यथा अपने आप ExoPlayer पर वापस लौट आता है।
- DLNA और मल्टी-यूज़र प्रोफ़ाइल लागू नहीं हैं। TMDB मेटाडेटा डिफ़ॉल्ट रूप से बंद (वैकल्पिक)।

## इंस्टॉलेशन

Releases में दो पैकेज हैं:

- `TVboxOS-TV-*.apk`: TV / TV बॉक्स, Leanback लॉन्चर, लैंडस्केप + रिमोट।
- `TVboxOS-Mobile-*.apk`: फ़ोन / टैबलेट, सामान्य लॉन्चर, पोर्ट्रेट + जेस्चर।

दोनों एक ही डेटा परत और प्लेयर साझा करते हैं। रिलीज़ कीस्टोर न होने पर डिबग हस्ताक्षर का उपयोग होता है (व्यक्तिगत उपयोग और परीक्षण के लिए)।

## बिल्ड

JDK 17 और Android SDK 34 आवश्यक हैं।

```bash
./gradlew :app:assembleTvRelease :app:assembleMobileRelease
./gradlew :app:testTvDebugUnitTest
./gradlew :app:lintTvDebug
```

## गोपनीयता

यह प्रोजेक्ट कोई व्यक्तिगत जानकारी एकत्र या अपलोड नहीं करता। सारा डेटा ऐप की निजी निर्देशिका में रहता है; नेटवर्क अनुरोध आपकी क्रियाओं से आपके द्वारा दिए गए तृतीय-पक्ष पतों पर ही जाते हैं।

## अस्वीकरण

यह प्रोजेक्ट **बिना किसी सामग्री वाला सामान्य प्लेबैक शेल** है: यह कोई फ़िल्म, लाइव प्रसारण या API पता होस्ट, अनुशंसित या अनुक्रमित नहीं करता और तृतीय-पक्ष क्रॉलर स्क्रिप्ट नहीं चलाता। इसका उपयोग केवल कानून की सीमा में करें और केवल उन्हीं स्रोतों से जोड़ें जिन तक आपको **कानूनी पहुँच का अधिकार** है। तृतीय-पक्ष स्रोतों की वैधता और सुरक्षा की ज़िम्मेदारी उनके संचालकों और आपकी है। केवल इस रिपॉज़िटरी के Releases या आधिकारिक वेबसाइट से ही इंस्टॉल करें। सॉफ़्टवेयर «जैसा है» बिना वारंटी, MIT लाइसेंस के अंतर्गत प्रदान किया गया है; पूरी शर्तें (अंग्रेज़ी और चीनी में) [`DISCLAIMER.md`](DISCLAIMER.md) में हैं।

## लाइसेंस

MIT License, देखें [LICENSE](LICENSE)। पूरा दस्तावेज़ (चीनी): [README.md](README.md) · (अंग्रेज़ी): [README.en.md](README.en.md)।