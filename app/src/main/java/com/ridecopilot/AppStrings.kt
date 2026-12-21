package com.ridecopilot

import java.util.Locale
import kotlin.math.roundToInt

data class LanguageOption(val code: String, val label: String)

object AppStrings {

    val SUPPORTED_LANGUAGES: List<LanguageOption> = listOf(
        LanguageOption("en", "English"),
        LanguageOption("fr", "Français"),
        LanguageOption("hi", "हिन्दी (Hindi)"),
        LanguageOption("bn", "বাংলা (Bengali)"),
        LanguageOption("mr", "मराठी (Marathi)"),
        LanguageOption("te", "తెలుగు (Telugu)"),
        LanguageOption("ta", "தமிழ் (Tamil)"),
        LanguageOption("kn", "ಕನ್ನಡ (Kannada)"),
        LanguageOption("ml", "മലയാളം (Malayalam)"),
        LanguageOption("gu", "ગુજરાતી (Gujarati)"),
        LanguageOption("pa", "ਪੰਜਾਬੀ (Punjabi)")
    )

    fun indexOfLang(code: String): Int =
        SUPPORTED_LANGUAGES.indexOfFirst { it.code == code }.coerceAtLeast(0)

    fun ttsLocale(lang: String): Locale = when (lang) {
        "fr" -> Locale.FRANCE
        "hi" -> Locale("hi", "IN")
        "bn" -> Locale("bn", "IN")
        "mr" -> Locale("mr", "IN")
        "te" -> Locale("te", "IN")
        "ta" -> Locale("ta", "IN")
        "kn" -> Locale("kn", "IN")
        "ml" -> Locale("ml", "IN")
        "gu" -> Locale("gu", "IN")
        "pa" -> Locale("pa", "IN")
        else -> Locale("en", "IN")
    }

    fun tabDashboard(lang: String) = when (lang) {
        "fr" -> "Tableau"
        "hi" -> "डैशबोर्ड"
        "bn" -> "ড্যাশবোর্ড"
        "mr" -> "डॅशबोर्ड"
        "te" -> "డాష్‌బోర్డ్"
        "ta" -> "டாஷ்போர்டு"
        "kn" -> "ಡ್ಯಾಶ್‌ಬೋರ್ಡ್"
        "ml" -> "ഡാഷ്‌ബോർഡ്"
        "gu" -> "ડેશબોર્ડ"
        "pa" -> "ਡੈਸ਼ਬੋਰਡ"
        else -> "Dashboard"
    }

    fun tabSettings(lang: String) = when (lang) {
        "fr" -> "Réglages"
        "hi" -> "सेटिंग्स"
        "bn" -> "সেটিংস"
        "mr" -> "सेटिंग्ज"
        "te" -> "సెట్టింగ్స్"
        "ta" -> "அமைப்புகள்"
        "kn" -> "ಸೆಟ್ಟಿಂಗ್ಸ್"
        "ml" -> "സെറ്റിംഗ്സ്"
        "gu" -> "સેટિંગ્સ"
        "pa" -> "ਸੈਟਿੰਗਾਂ"
        else -> "Settings"
    }

    fun tabPro(lang: String) = when (lang) {
        "fr" -> "Pro"
        "hi" -> "प्रो"
        "bn" -> "প্রো"
        "mr" -> "प्रो"
        "te" -> "ప్రో"
        "ta" -> "ப்ரோ"
        "kn" -> "ಪ್ರೋ"
        "ml" -> "പ്രോ"
        "gu" -> "પ્રો"
        "pa" -> "ਪ੍ਰੋ"
        else -> "Pro"
    }

    fun heroStatusOn(lang: String) = when (lang) {
        "fr" -> "● ACTIF"
        "hi" -> "● चालू"
        "bn" -> "● চালু"
        "mr" -> "● सुरू"
        "te" -> "● ఆన్"
        "ta" -> "● இயக்கம்"
        "kn" -> "● ಆನ್"
        "ml" -> "● ഓൺ"
        "gu" -> "● ચાલુ"
        "pa" -> "● ਚਾਲੂ"
        else -> "● ON"
    }

    fun heroStatusOff(lang: String) = when (lang) {
        "fr" -> "● PAUSE"
        "hi" -> "● बंद"
        "bn" -> "● বন্ধ"
        "mr" -> "● थांबवले"
        "te" -> "● ఆఫ్"
        "ta" -> "● நிறுத்தம்"
        "kn" -> "● ಆಫ್"
        "ml" -> "● ഓഫ്"
        "gu" -> "● બંધ"
        "pa" -> "● ਬੰਦ"
        else -> "● PAUSED"
    }

    fun copilotActive(lang: String) = when (lang) {
        "fr" -> "🟢 TAFER ACTIF · Uber, Rapido & Maps"
        "hi" -> "🟢 Tafer चालू है · Uber, Rapido और Maps"
        "bn" -> "🟢 Tafer চালু · Uber, Rapido ও Maps"
        "mr" -> "🟢 Tafer सुरू आहे · Uber, Rapido आणि Maps"
        "te" -> "🟢 Tafer యాక్టివ్ · Uber, Rapido & Maps"
        "ta" -> "🟢 Tafer இயக்கத்தில் · Uber, Rapido & Maps"
        "kn" -> "🟢 Tafer ಸಕ್ರಿಯವಾಗಿದೆ · Uber, Rapido & Maps"
        "ml" -> "🟢 Tafer സജീവമാണ് · Uber, Rapido & Maps"
        "gu" -> "🟢 Tafer ચાલુ છે · Uber, Rapido અને Maps"
        "pa" -> "🟢 Tafer ਚਾਲੂ ਹੈ · Uber, Rapido ਅਤੇ Maps"
        else -> "🟢 TAFER ACTIVE · Watching Uber, Rapido & Maps"
    }

    fun copilotPaused(lang: String) = when (lang) {
        "fr" -> "⏸ TAFER EN PAUSE"
        "hi" -> "⏸ Tafer रुका हुआ है"
        "bn" -> "⏸ Tafer বন্ধ আছে"
        "mr" -> "⏸ Tafer थांबवले आहे"
        "te" -> "⏸ Tafer ఆపబడింది"
        "ta" -> "⏸ Tafer இடைநிறுத்தப்பட்டது"
        "kn" -> "⏸ Tafer ವಿರಾಮದಲ್ಲಿದೆ"
        "ml" -> "⏸ Tafer നിർത്തിവച്ചു"
        "gu" -> "⏸ Tafer બંધ છે"
        "pa" -> "⏸ Tafer ਰੁਕਿਆ ਹੋਇਆ ਹੈ"
        else -> "⏸ TAFER PAUSED"
    }

    fun copilotPausedDesc(lang: String) = when (lang) {
        "fr" -> "Touchez le bouton ON en haut ou activez Tafer dans Réglages."
        "hi" -> "लाइव अलर्ट के लिए ऊपर ON दबाएँ या सेटिंग्स में 'Tafer enabled' ऑन करें।"
        "bn" -> "লাইভ অ্যালার্টের জন্য সেটিংসে 'Tafer enabled' চালু করুন।"
        "mr" -> "लाइव्ह अलर्टसाठी सेटिंग्जमध्ये 'Tafer enabled' सुरू करा."
        "te" -> "లైవ్ అలర్ట్‌ల కోసం సెట్టింగ్స్‌లో 'Tafer enabled' ఆన్ చేయండి."
        "ta" -> "நேரடி அறிவிப்புகளுக்கு அமைப்புகளில் 'Tafer enabled' இயக்கவும்."
        "kn" -> "ಲೈವ್ ಅಲರ್ಟ್‌ಗಳಿಗಾಗಿ ಸೆಟ್ಟಿಂಗ್ಸ್‌ನಲ್ಲಿ 'Tafer enabled' ಆನ್ ಮಾಡಿ."
        "ml" -> "ലൈവ് അലർട്ടുകൾക്കായി സെറ്റിംഗ്സിൽ 'Tafer enabled' ഓൺ ചെയ്യുക."
        "gu" -> "લાઇવ એલર્ટ માટે સેટિંગ્સમાં 'Tafer enabled' ચાલુ કરો."
        "pa" -> "ਲਾਈਵ ਅਲਰਟ ਲਈ ਸੈਟਿੰਗਾਂ ਵਿੱਚ 'Tafer enabled' ਚਾਲੂ ਕਰੋ।"
        else -> "Tap the PAUSED pill above or enable Tafer in Settings to resume live alerts."
    }

    fun setupIncomplete(lang: String, count: Int) = when (lang) {
        "fr" -> "⚠ CONFIGURATION INCOMPLÈTE ($count/3 autorisations)"
        "hi" -> "⚠ सेटअप अधूरा ($count/3 अनुमतियाँ)"
        "bn" -> "⚠ সেটআপ অসম্পূর্ণ ($count/3 অনুমতি)"
        "mr" -> "⚠ सेटअप अपूर्ण ($count/3 परवानग्या)"
        "te" -> "⚠ సెటప్ అసంపూర్ణం ($count/3 అనుమతులు)"
        "ta" -> "⚠ அமைப்பு முழுமையடையவில்லை ($count/3 அனுமதிகள்)"
        "kn" -> "⚠ ಸೆಟಪ್ ಅಪೂರ್ಣ ($count/3 ಅನುಮತಿಗಳು)"
        "ml" -> "⚠ സെറ്റപ്പ് അപൂർണ്ണം ($count/3 അനുമതികൾ)"
        "gu" -> "⚠ સેટઅપ અધૂરું ($count/3 પરવાનગીઓ)"
        "pa" -> "⚠ ਸੈੱਟਅੱਪ ਅਧੂਰਾ ($count/3 ਇਜਾਜ਼ਤਾਂ)"
        else -> "⚠ SETUP INCOMPLETE ($count/3 permissions enabled)"
    }

    fun setupIncompleteDesc(lang: String) = when (lang) {
        "fr" -> "Activez les autorisations ci-dessous pour afficher les alertes sur Maps."
        "hi" -> "Maps के ऊपर अलर्ट दिखाने के लिए नीचे टैप करके सेटअप पूरा करें।"
        "bn" -> "Maps-এর উপর অ্যালার্ট দেখতে নিচে ট্যাপ করে সেটআপ সম্পূর্ণ করুন।"
        "mr" -> "Maps वर अलर्ट दिसण्यासाठी खाली टॅप करून सेटअप पूर्ण करा."
        "te" -> "Maps పై అలర్ట్‌లు కనిపించడానికి క్రింద ట్యాప్ చేసి సెటప్ పూర్తి చేయండి."
        "ta" -> "Maps மேல் அறிவிப்பு வர கீழே தட்டி அமைப்பை முடிக்கவும்."
        "kn" -> "Maps ಮೇಲೆ ಅಲರ್ಟ್ ತೋರಿಸಲು ಕೆಳಗೆ ಟ್ಯಾಪ್ ಮಾಡಿ ಸೆಟಪ್ ಪೂರ್ಣಗೊಳಿಸಿ."
        "ml" -> "Maps-ന് മുകളിൽ അലർട്ട് ലഭിക്കാൻ താഴെ ടാപ്പ് ചെയ്ത് സെറ്റപ്പ് പൂർത്തിയാക്കുക."
        "gu" -> "Maps ઉપર એલર્ટ જોવા માટે નીચે ટેપ કરીને સેટઅપ પૂર્ણ કરો."
        "pa" -> "Maps ਉੱਤੇ ਅਲਰਟ ਦੇਖਣ ਲਈ ਹੇਠਾਂ ਟੈਪ ਕਰਕੇ ਸੈੱਟਅੱਪ ਪੂਰਾ ਕਰੋ।"
        else -> "Tap below to finish the 30-second setup so alerts pop up over Maps."
    }

    fun btnCompleteSetup(lang: String) = when (lang) {
        "fr" -> "Terminer la configuration →"
        "hi" -> "सेटअप पूरा करें →"
        "bn" -> "সেটআপ সম্পূর্ণ করুন →"
        "mr" -> "सेटअप पूर्ण करा →"
        "te" -> "సెటప్ పూర్తి చేయండి →"
        "ta" -> "அமைப்பை முடிக்கவும் →"
        "kn" -> "ಸೆಟಪ್ ಪೂರ್ಣಗೊಳಿಸಿ →"
        "ml" -> "സെറ്റപ്പ് പൂർത്തിയാക്കുക →"
        "gu" -> "સેટઅપ પૂર્ણ કરો →"
        "pa" -> "ਸੈੱਟਅੱਪ ਪੂਰਾ ਕਰੋ →"
        else -> "Complete Setup (Enable Permissions) →"
    }

    fun accessPaused(lang: String) = when (lang) {
        "fr" -> "🔒 ACCÈS SUSPENDU"
        "hi" -> "🔒 एक्सेस रुका हुआ है"
        "bn" -> "🔒 অ্যাক্সেস বন্ধ আছে"
        "mr" -> "🔒 प्रवेश थांबवला आहे"
        "te" -> "🔒 యాక్సెస్ నిలిపివేయబడింది"
        "ta" -> "🔒 அணுகல் நிறுத்தப்பட்டது"
        "kn" -> "🔒 ಪ್ರವೇಶ ನಿಲ್ಲಿಸಲಾಗಿದೆ"
        "ml" -> "🔒 ആക്സസ് നിർത്തിവച്ചു"
        "gu" -> "🔒 એક્સેસ બંધ છે"
        "pa" -> "🔒 ਐਕਸੈੱਸ ਰੋਕਿਆ ਗਿਆ ਹੈ"
        else -> "🔒 ACCESS PAUSED"
    }

    fun mapsWaiting(lang: String) = when (lang) {
        "fr" -> "📍 Google Maps : aucun trajet actif — lancez la navigation"
        "hi" -> "📍 Google Maps: अभी कोई रूट नहीं — नेविगेशन शुरू करें"
        "bn" -> "📍 Google Maps: কোনো রুট চালু নেই — নেভিগেশন শুরু করুন"
        "mr" -> "📍 Google Maps: कोणताही मार्ग नाही — नेव्हिगेशन सुरू करा"
        "te" -> "📍 Google Maps: యాక్టివ్ రూట్ లేదు — నావిగేషన్ ప్రారంభించండి"
        "ta" -> "📍 Google Maps: பாதை இல்லை — வழிசெலுத்தலைத் தொடங்குங்கள்"
        "kn" -> "📍 Google Maps: ಸಕ್ರಿಯ ರೂಟ್ ಇಲ್ಲ — ನ್ಯಾವಿಗೇಷನ್ ಪ್ರಾರಂಭಿಸಿ"
        "ml" -> "📍 Google Maps: റൂട്ട് ഇല്ല — നാവിഗേഷൻ ആരംഭിക്കുക"
        "gu" -> "📍 Google Maps: કોઈ રૂટ નથી — નેવિગેશન શરૂ કરો"
        "pa" -> "📍 Google Maps: ਕੋਈ ਰੂਟ ਨਹੀਂ — ਨੈਵੀਗੇਸ਼ਨ ਸ਼ੁਰੂ ਕਰੋ"
        else -> "📍 Google Maps: No active route yet — start navigation in Google Maps"
    }

    fun gpsLocked(lang: String) = when (lang) {
        "fr" -> "GPS verrouillé ✓"
        "hi" -> "GPS लॉक ✓"
        "bn" -> "GPS লক ✓"
        "mr" -> "GPS लॉक ✓"
        "te" -> "GPS లాక్ ✓"
        "ta" -> "GPS இணைக்கப்பட்டது ✓"
        "kn" -> "GPS ಲಾಕ್ ✓"
        "ml" -> "GPS ലോക്ക് ✓"
        "gu" -> "GPS લોક ✓"
        "pa" -> "GPS ਲੌਕ ✓"
        else -> "GPS locked ✓"
    }

    fun filterPrefix(lang: String, filterLabel: String, maxKm: Double, maxMin: Int) = when (lang) {
        "fr" -> "🎯 Filtre : $filterLabel · Détour max ≤ $maxKm km (≤ $maxMin min)"
        "hi" -> "🎯 फ़िल्टर: $filterLabel · अधिकतम दूरी ≤ $maxKm km (≤ $maxMin min)"
        "bn" -> "🎯 ফিল্টার: $filterLabel · সর্বোচ্চ দূরত্ব ≤ $maxKm km (≤ $maxMin min)"
        "mr" -> "🎯 फिल्टर: $filterLabel · कमाल अंतर ≤ $maxKm km (≤ $maxMin min)"
        "te" -> "🎯 ఫిల్టర్: $filterLabel · గరిష్ట దూరం ≤ $maxKm km (≤ $maxMin min)"
        "ta" -> "🎯 வடிகட்டி: $filterLabel · அதிகபட்ச தூரம் ≤ $maxKm km (≤ $maxMin min)"
        "kn" -> "🎯 ಫಿಲ್ಟರ್: $filterLabel · ಗರಿಷ್ಠ ದೂರ ≤ $maxKm km (≤ $maxMin min)"
        "ml" -> "🎯 ഫിൽട്ടർ: $filterLabel · പരമാവധി ദൂരം ≤ $maxKm km (≤ $maxMin min)"
        "gu" -> "🎯 ફિલ્ટર: $filterLabel · મહત્તમ અંતર ≤ $maxKm km (≤ $maxMin min)"
        "pa" -> "🎯 ਫਿਲਟਰ: $filterLabel · ਵੱਧ ਤੋਂ ਵੱਧ ਦੂਰੀ ≤ $maxKm km (≤ $maxMin min)"
        else -> "🎯 Filter: $filterLabel · Max detour ≤ $maxKm km (≤ $maxMin min) from Maps dest"
    }

    fun dashboardSectionTitle(lang: String) = when (lang) {
        "fr" -> "Performances du jour"
        "hi" -> "आज का प्रदर्शन"
        "bn" -> "আজকের পারফরম্যান্স"
        "mr" -> "आजची कामगिरी"
        "te" -> "నేటి పనితీరు"
        "ta" -> "இன்றைய செயல்திறன்"
        "kn" -> "ಇಂದಿನ ಸಾಧನೆ"
        "ml" -> "ഇന്നത്തെ പ്രകടനം"
        "gu" -> "આજનું પ્રદર્શન"
        "pa" -> "ਅੱਜ ਦੀ ਕਾਰਗੁਜ਼ਾਰੀ"
        else -> "Today's Performance"
    }

    fun kpiNetProfit(lang: String) = when (lang) {
        "fr" -> "BÉNÉFICE NET"
        "hi" -> "शुद्ध लाभ"
        "bn" -> "নিট লাভ"
        "mr" -> "निव्वळ नफा"
        else -> "NET PROFIT"
    }

    fun kpiAvgNetKm(lang: String) = when (lang) {
        "fr" -> "MOY. NET / KM"
        "hi" -> "औसत नेट / किमी"
        "bn" -> "গড় নিট / কিমি"
        "mr" -> "सरासरी निव्वळ / किमी"
        else -> "AVG NET / KM"
    }

    fun kpiAcceptedRides(lang: String) = when (lang) {
        "fr" -> "COURSES ACCEPTÉES"
        "hi" -> "स्वीकृत राइड्स"
        "bn" -> "গৃহীত রাইড"
        "mr" -> "स्वीकारलेल्या राइड्स"
        else -> "ACCEPTED RIDES"
    }

    fun kpiOffersFiltered(lang: String) = when (lang) {
        "fr" -> "OFFRES ANALYSÉES"
        "hi" -> "फ़िल्टर किए ऑफ़र"
        "bn" -> "ফিল্টারকৃত অফার"
        "mr" -> "फिल्टर केलेल्या ऑफर"
        else -> "OFFERS SCREENED"
    }

    fun feedTitle(lang: String) = when (lang) {
        "fr" -> "Flux des offres"
        "hi" -> "लाइव ऑफ़र फ़ीड"
        "bn" -> "লাইভ অফার ফিড"
        "mr" -> "लाइव्ह ऑफर फीड"
        else -> "Live Offer Feed"
    }

    fun quickTestLabel(lang: String) = when (lang) {
        "fr" -> "Tester une offre :"
        "hi" -> "ऑफ़र टेस्ट करें:"
        "bn" -> "অফার টেস্ট করুন:"
        "mr" -> "ऑफर तपासा:"
        else -> "Quick Test:"
    }

    fun emptyTitle(lang: String) = when (lang) {
        "fr" -> "Aucune offre enregistrée"
        "hi" -> "अभी कोई ऑफ़र नहीं मिला"
        "bn" -> "এখনো কোনো অফার আসেনি"
        "mr" -> "अजून कोणतीही ऑफर नाही"
        "te" -> "ఇంకా ఆఫర్లు ఏవీ రాలేదు"
        "ta" -> "இன்னும் எந்த சவாரியும் இல்லை"
        "kn" -> "ಇನ್ನೂ ಯಾವುದೇ ಆಫರ್ ಇಲ್ಲ"
        "ml" -> "ഇതുവരെ ഓഫറുകളൊന്നുമില്ല"
        "gu" -> "હજુ કોઈ ઓફર મળી નથી"
        "pa" -> "ਅਜੇ ਕੋਈ ਆਫਰ ਨਹੀਂ ਮਿਲਿਆ"
        else -> "No offers tracked yet"
    }

    fun emptySubtitle(lang: String) = when (lang) {
        "fr" -> "Ouvrez Uber ou Rapido avec Google Maps — ou utilisez les boutons de test ci-dessus."
        "hi" -> "Google Maps के साथ Uber या Rapido खोलें — या ऊपर टेस्ट बटन दबाएँ।"
        "bn" -> "Google Maps-এর সাথে Uber বা Rapido খুলুন — অফারগুলো এখানে লাইভ দেখা যাবে।"
        "mr" -> "Google Maps सोबत Uber किंवा Rapido उघडा — ऑफर येथे लाइव्ह दिसतील."
        "te" -> "Google Maps తో Uber లేదా Rapido తెరవండి — ఆఫర్లు ఇక్కడ లైవ్‌లో కనిపిస్తాయి."
        "ta" -> "Google Maps உடன் Uber அல்லது Rapido திறக்கவும் — சவாரிகள் இங்கே நேரடியாகத் தெரியும்."
        "kn" -> "Google Maps ಜೊತೆ Uber ಅಥವಾ Rapido ತೆರೆಯಿರಿ — ಆಫರ್‌ಗಳು ಇಲ್ಲಿ ಲೈವ್ ಕಾಣಿಸುತ್ತವೆ."
        "ml" -> "Google Maps-നൊപ്പം Uber അല്ലെങ്കിൽ Rapido തുറക്കുക — ഓഫറുകൾ ഇവിടെ ലൈവ് കാണാം."
        "gu" -> "Google Maps સાથે Uber અથવા Rapido ખોલો — ઓફર અહીં લાઇવ દેખાશે."
        "pa" -> "Google Maps ਨਾਲ Uber ਜਾਂ Rapido ਖੋਲ੍ਹੋ — ਆਫਰ ਇੱਥੇ ਲਾਈਵ ਦਿਖਣਗੇ।"
        else -> "Open Uber or Rapido alongside Google Maps — or tap a Quick Test button above."
    }

    fun verdictBadge(lang: String, verdict: String) = when (verdict) {
        "ACCEPT" -> when (lang) {
            "fr" -> "🟢 ACCEPTER"
            "hi" -> "🟢 लें (ACCEPT)"
            "bn" -> "🟢 নিন (ACCEPT)"
            "mr" -> "🟢 घ्या (ACCEPT)"
            "te" -> "🟢 తీసుకోండి"
            "ta" -> "🟢 ஏற்கவும்"
            "kn" -> "🟢 ತೆಗೆದುಕೊಳ್ಳಿ"
            "ml" -> "🟢 എടുക്കാം"
            "gu" -> "🟢 લો (ACCEPT)"
            "pa" -> "🟢 ਲਓ (ACCEPT)"
            else -> "🟢 ACCEPT"
        }
        "MAYBE" -> when (lang) {
            "fr" -> "🟠 MOYEN"
            "hi" -> "🟠 सोचें (MAYBE)"
            "bn" -> "🟠 ভাবুন (MAYBE)"
            "mr" -> "🟠 विचार करा"
            "te" -> "🟠 ఆలోచించండి"
            "ta" -> "🟠 யோசிக்கவும்"
            "kn" -> "🟠 ಪರಿಗಣಿಸಿ"
            "ml" -> "🟠 ആലോചിക്കാം"
            "gu" -> "🟠 વિચારો"
            "pa" -> "🟠 ਸੋਚੋ (MAYBE)"
            else -> "🟠 MAYBE"
        }
        else -> when (lang) {
            "fr" -> "🔴 REFUSER"
            "hi" -> "🔴 छोड़ें (SKIP)"
            "bn" -> "🔴 বাদ দিন"
            "mr" -> "🔴 सोडा (SKIP)"
            "te" -> "🔴 వదిలేయండి"
            "ta" -> "🔴 தவிர்க்கவும்"
            "kn" -> "🔴 ಬಿಡಿ (SKIP)"
            "ml" -> "🔴 ഒഴിവാക്കാം"
            "gu" -> "🔴 છોડો (SKIP)"
            "pa" -> "🔴 ਛੱਡੋ (SKIP)"
            else -> "🔴 SKIP"
        }
    }

    fun alertBadge(lang: String, shown: Boolean) = if (shown) {
        when (lang) {
            "fr" -> "🔔 AFFICHÉ"
            "hi" -> "🔔 दिखाया गया"
            "bn" -> "🔔 দেখানো হয়েছে"
            "mr" -> "🔔 दाखवले"
            "te" -> "🔔 చూపించబడింది"
            "ta" -> "🔔 காட்டப்பட்டது"
            "kn" -> "🔔 ತೋರಿಸಲಾಗಿದೆ"
            "ml" -> "🔔 കാണിച്ചു"
            "gu" -> "🔔 બતાવ્યું"
            "pa" -> "🔔 ਦਿਖਾਇਆ ਗਿਆ"
            else -> "🔔 SHOWN"
        }
    } else {
        when (lang) {
            "fr" -> "🔇 FILTRÉ"
            "hi" -> "🔇 फ़िल्टर किया"
            "bn" -> "🔇 ফিল্টার করা হয়েছে"
            "mr" -> "🔇 फिल्टर केले"
            "te" -> "🔇 ఫిల్టర్ చేయబడింది"
            "ta" -> "🔇 வடிகட்டப்பட்டது"
            "kn" -> "🔇 ಫಿಲ್ಟರ್ ಆಗಿದೆ"
            "ml" -> "🔇 ഫിൽട്ടർ ചെയ്തു"
            "gu" -> "🔇 ફિલ્ટર થયું"
            "pa" -> "🔇 ਫਿਲਟਰ ਕੀਤਾ"
            else -> "🔇 FILTERED"
        }
    }

    fun btnSaveSettings(lang: String) = when (lang) {
        "fr" -> "Enregistrer les réglages"
        "hi" -> "सेटिंग्स सेव करें"
        "bn" -> "সেটিংস সেভ করুন"
        "mr" -> "सेटिंग्ज सेव्ह करा"
        "te" -> "సెట్టింగ్స్ సేవ్ చేయండి"
        "ta" -> "அமைப்புகளைச் சேமிக்கவும்"
        "kn" -> "ಸೆಟ್ಟಿಂಗ್ಸ್ ಉಳಿಸಿ"
        "ml" -> "സെറ്റിംഗ്സ് സേവ് ചെയ്യുക"
        "gu" -> "સેટિંગ્સ સેવ કરો"
        "pa" -> "ਸੈਟਿੰਗਾਂ ਸੇਵ ਕਰੋ"
        else -> "Save Settings"
    }

    fun btnEditProfile(lang: String) = when (lang) {
        "fr" -> "Changer de véhicule / profil"
        "hi" -> "वाहन / प्रोफ़ाइल बदलें"
        "bn" -> "গাড়ি / প্রোফাইল বদলান"
        "mr" -> "वाहन / प्रोफाइल बदला"
        "te" -> "వాహనం / ప్రొఫైల్ మార్చండి"
        "ta" -> "வாகனம் / சுயவிவரத்தை மாற்றவும்"
        "kn" -> "ವಾಹನ / ಪ್ರೊಫೈಲ್ ಬದಲಿಸಿ"
        "ml" -> "വാഹനം / പ്രൊഫൈൽ മാറ്റുക"
        "gu" -> "વાહન / પ્રોફાઇલ બદલો"
        "pa" -> "ਵਾਹਨ / ਪ੍ਰੋਫਾਈਲ ਬਦਲੋ"
        else -> "Change Vehicle / Edit Profile"
    }

    fun btnClear(lang: String) = when (lang) {
        "fr" -> "Effacer"
        "hi" -> "साफ़ करें"
        "bn" -> "মুছুন"
        "mr" -> "क्लिअर"
        "te" -> "క్లియర్"
        "ta" -> "அழி"
        "kn" -> "ಅಳಿಸಿ"
        "ml" -> "മായ്ക്കുക"
        "gu" -> "ક્લિયર"
        "pa" -> "ਸਾਫ਼ ਕਰੋ"
        else -> "Clear"
    }

    fun overlayLogBtn(lang: String) = when (lang) {
        "fr" -> "Noter ✓"
        "hi" -> "सेव ✓"
        "bn" -> "সেভ ✓"
        "mr" -> "सेव्ह ✓"
        "te" -> "సేవ్ ✓"
        "ta" -> "சேமி ✓"
        "kn" -> "ಸೇವ್ ✓"
        "ml" -> "സേവ് ✓"
        "gu" -> "સેવ ✓"
        "pa" -> "ਸੇਵ ✓"
        else -> "Log ✓"
    }

    fun loggedBtnLabel(lang: String, logged: Boolean) = if (logged) {
        when (lang) {
            "fr" -> "✓ Notée"
            "hi" -> "✓ सेव है"
            else -> "✓ Logged"
        }
    } else {
        overlayLogBtn(lang)
    }

    fun settingsQuickTitle(lang: String) = when (lang) {
        "fr" -> "Contrôles rapides & alertes"
        "hi" -> "त्वरित नियंत्रण और अलर्ट"
        else -> "Quick Controls & Alerts"
    }

    fun settingsProfileTitle(lang: String) = when (lang) {
        "fr" -> "Langue & profil conducteur"
        "hi" -> "भाषा और ड्राइवर प्रोफ़ाइल"
        else -> "Language & Driver Profile"
    }

    fun settingsProfitTitle(lang: String) = when (lang) {
        "fr" -> "Règles de rentabilité"
        "hi" -> "मुनाफ़ा नियम"
        else -> "Profitability Rules"
    }

    fun settingsRouteTitle(lang: String) = when (lang) {
        "fr" -> "Limites de prise en charge & trajet"
        "hi" -> "पिकअप और रूट सीमाएँ"
        else -> "Pickup & Route Limits"
    }

    fun settingsPermissionsTitle(lang: String) = when (lang) {
        "fr" -> "Autorisations (4/4)"
        "hi" -> "अनुमतियाँ स्वास्थ्य जाँच"
        else -> "Permissions Health Check"
    }

    fun spokenAdvice(lang: String, verdict: DecisionVerdict, netProfit: Double, netPerKm: Double, fallback: String): String {
        val net = netProfit.roundToInt()
        val perKm = netPerKm.roundToInt()
        return when (lang) {
            "fr" -> when (verdict) {
                DecisionVerdict.ACCEPT -> "Bonne course ! Net $net, $perKm par kilomètre."
                DecisionVerdict.MAYBE -> "Course moyenne. Net $net."
                DecisionVerdict.DECLINE -> "À éviter."
            }
            "hi" -> when (verdict) {
                DecisionVerdict.ACCEPT -> "अच्छी राइड है! नेट $net रुपये, $perKm रुपये प्रति किलोमीटर।"
                DecisionVerdict.MAYBE -> "ठीक-ठाक राइड है। नेट $net रुपये।"
                DecisionVerdict.DECLINE -> "यह राइड छोड़ दें।"
            }
            "bn" -> when (verdict) {
                DecisionVerdict.ACCEPT -> "ভালো রাইড! নেট $net টাকা, প্রতি কিলোমিটারে $perKm টাকা।"
                DecisionVerdict.MAYBE -> "মোটামুটি রাইড। নেট $net টাকা।"
                DecisionVerdict.DECLINE -> "এই রাইড বাদ দিন।"
            }
            "mr" -> when (verdict) {
                DecisionVerdict.ACCEPT -> "चांगली राइड आहे! निव्वळ $net रुपये, प्रति किलोमीटर $perKm रुपये."
                DecisionVerdict.MAYBE -> "ठीकठाक राइड आहे. निव्वळ $net रुपये."
                DecisionVerdict.DECLINE -> "ही राइड सोडून द्या."
            }
            "te" -> when (verdict) {
                DecisionVerdict.ACCEPT -> "మంచి రైడ్! నెట్ $net రూపాయలు, కిలోమీటర్‌కు $perKm రూపాయలు."
                DecisionVerdict.MAYBE -> "సాధారణ రైడ్. నెట్ $net రూపాయలు."
                DecisionVerdict.DECLINE -> "ఈ రైడ్ వదిలేయండి."
            }
            "ta" -> when (verdict) {
                DecisionVerdict.ACCEPT -> "நல்ல சவாரி! நிகர லாபம் $net ரூபாய், கிலோமீட்டருக்கு $perKm ரூபாய்."
                DecisionVerdict.MAYBE -> "சாதாரண சவாரி. நிகர லாபம் $net ரூபாய்."
                DecisionVerdict.DECLINE -> "இந்த சவாரியை தவிர்க்கவும்."
            }
            "kn" -> when (verdict) {
                DecisionVerdict.ACCEPT -> "ಒಳ್ಳೆಯ ರೈಡ್! ನೆಟ್ $net ರೂಪಾಯಿ, ಪ್ರತಿ ಕಿಲೋಮೀಟರ್ $perKm ರೂಪಾಯಿ."
                DecisionVerdict.MAYBE -> "ಸಾಮಾನ್ಯ ರೈಡ್. ನೆಟ್ $net ರೂಪಾಯಿ."
                DecisionVerdict.DECLINE -> "ಈ ರೈಡ್ ಬಿಡಿ."
            }
            "ml" -> when (verdict) {
                DecisionVerdict.ACCEPT -> "നല്ല റൈഡ് ആണ്! നെറ്റ് $net രൂപ, കിലോമീറ്ററിന് $perKm രൂപ."
                DecisionVerdict.MAYBE -> "സാധാരണ റൈഡ്. നെറ്റ് $net രൂപ."
                DecisionVerdict.DECLINE -> "ഈ റൈഡ് ഒഴിവാക്കുക."
            }
            "gu" -> when (verdict) {
                DecisionVerdict.ACCEPT -> "સારી રાઇડ છે! નેટ $net રૂપિયા, પ્રતિ કિલોમીટર $perKm રૂપિયા."
                DecisionVerdict.MAYBE -> "ઠીકઠાક રાઇડ છે. નેટ $net રૂપિયા."
                DecisionVerdict.DECLINE -> "આ રાઇડ છોડી દો."
            }
            "pa" -> when (verdict) {
                DecisionVerdict.ACCEPT -> "ਵਧੀਆ ਰਾਈਡ ਹੈ! ਨੈੱਟ $net ਰੁਪਏ, ਪ੍ਰਤੀ ਕਿਲੋਮੀਟਰ $perKm ਰੁਪਏ।"
                DecisionVerdict.MAYBE -> "ਠੀਕ-ਠਾਕ ਰਾਈਡ ਹੈ। ਨੈੱਟ $net ਰੁਪਏ।"
                DecisionVerdict.DECLINE -> "ਇਹ ਰਾਈਡ ਛੱਡ ਦਿਓ।"
            }
            else -> fallback
        }
    }

    fun onbTitle(lang: String, step: Int) = when (step) {
        1 -> when (lang) {
            "fr" -> "Bienvenue sur\nTafer"
            "hi" -> "Tafer में स्वागत है"
            "bn" -> "Tafer-এ স্বাগতম"
            "mr" -> "Tafer मध्ये स्वागत आहे"
            "te" -> "Tafer కు స్వాగతం"
            "ta" -> "Tafer-க்கு வரவேற்கிறோம்"
            "kn" -> "Tafer ಗೆ ಸ್ವಾಗತ"
            "ml" -> "Tafer-ലേക്ക് സ്വാഗതം"
            "gu" -> "Tafer માં સ્વાગત છે"
            "pa" -> "Tafer ਵਿੱਚ ਜੀ ਆਇਆਂ ਨੂੰ"
            else -> "Welcome to\nTafer"
        }
        2 -> when (lang) {
            "fr" -> "Choisissez votre véhicule"
            "hi" -> "अपना वाहन चुनें"
            "bn" -> "আপনার গাড়ি বেছে নিন"
            "mr" -> "तुमचे वाहन निवडा"
            "te" -> "మీ వాహనాన్ని ఎంచుకోండి"
            "ta" -> "உங்கள் வாகனத்தைத் தேர்ந்தெடுக்கவும்"
            "kn" -> "ನಿಮ್ಮ ವಾಹನ ಆಯ್ಕೆಮಾಡಿ"
            "ml" -> "നിങ്ങളുടെ വാഹനം തിരഞ്ഞെടുക്കുക"
            "gu" -> "તમારું વાહન પસંદ કરો"
            "pa" -> "ਆਪਣਾ ਵਾਹਨ ਚੁਣੋ"
            else -> "Select Your Vehicle"
        }
        3 -> when (lang) {
            "fr" -> "Activez 3 autorisations"
            "hi" -> "3 ज़रूरी अनुमतियाँ चालू करें"
            "bn" -> "৩টি জরুরি অনুমতি চালু করুন"
            "mr" -> "3 आवश्यक परवानग्या सुरू करा"
            "te" -> "3 అనుమతులను ఆన్ చేయండి"
            "ta" -> "3 அனுமதிகளை இயக்கவும்"
            "kn" -> "3 ಅನುಮತಿಗಳನ್ನು ಆನ್ ಮಾಡಿ"
            "ml" -> "3 അനുമതികൾ ഓൺ ചെയ്യുക"
            "gu" -> "3 જરૂરી પરવાનગીઓ ચાલુ કરો"
            "pa" -> "3 ਜ਼ਰੂਰੀ ਇਜਾਜ਼ਤਾਂ ਚਾਲੂ ਕਰੋ"
            else -> "Turn On 3 Quick Permissions"
        }
        else -> when (lang) {
            "fr" -> "Vous êtes prêt à rouler !"
            "hi" -> "अब आप तैयार हैं!"
            "bn" -> "আপনি এখন প্রস্তুত!"
            "mr" -> "आता तुम्ही तयार आहात!"
            "te" -> "మీరు డ్రైవింగ్‌కు సిద్ధం!"
            "ta" -> "நீங்கள் ஓட்டத் தயார்!"
            "kn" -> "ನೀವು ಚಾಲನೆಗೆ ಸಿದ್ಧ!"
            "ml" -> "നിങ്ങൾ ഡ്രൈവിംഗിന് തയ്യാർ!"
            "gu" -> "હવે તમે તૈયાર છો!"
            "pa" -> "ਹੁਣ ਤੁਸੀਂ ਤਿਆਰ ਹੋ!"
            else -> "You're Ready to Drive!"
        }
    }

    fun onbSubtitle(lang: String, step: Int) = when (step) {
        1 -> when (lang) {
            "fr" -> "Créez votre profil en 30 secondes. Aucun mot de passe ni OTP."
            "hi" -> "30 सेकंड में प्रोफ़ाइल बनाएँ। कोई पासवर्ड नहीं चाहिए।"
            "bn" -> "৩০ সেকেন্ডে প্রোফাইল তৈরি করুন। কোনো পাসওয়ার্ড লাগবে না।"
            "mr" -> "30 सेकंदांत प्रोफाइल तयार करा. पासवर्ड आवश्यक नाही."
            "te" -> "30 సెకన్లలో ప్రొఫైల్ సృష్టించండి. పాస్‌వర్డ్ అవసరం లేదు."
            "ta" -> "30 வினாடிகளில் சுயவிவரத்தை உருவாக்கவும். கடவுச்சொல் தேவையில்லை."
            "kn" -> "30 ಸೆಕೆಂಡ್‌ನಲ್ಲಿ ಪ್ರೊಫೈಲ್ ರಚಿಸಿ. ಪಾಸ್‌ವರ್ಡ್ ಬೇಕಿಲ್ಲ."
            "ml" -> "30 സെക്കൻഡിൽ പ്രൊഫൈൽ ഉണ്ടാക്കൂ. പാസ്‌വേഡ് ആവശ്യമില്ല."
            "gu" -> "30 સેકન્ડમાં પ્રોફાઇલ બનાવો. પાસવર્ડની જરૂર નથી."
            "pa" -> "30 ਸਕਿੰਟਾਂ ਵਿੱਚ ਪ੍ਰੋਫਾਈਲ ਬਣਾਓ। ਕੋਈ ਪਾਸਵਰਡ ਨਹੀਂ ਚਾਹੀਦਾ।"
            else -> "Create your driver profile in 30 seconds. No password or OTP needed."
        }
        2 -> when (lang) {
            "fr" -> "Nous pré-remplissons le coût carburant/EV et vos objectifs de profit."
            "hi" -> "हम ईंधन/EV खर्च और मुनाफ़े के लक्ष्य अपने आप सेट कर देंगे।"
            "bn" -> "আমরা জ্বালানি/EV খরচ ও লাভের লক্ষ্য স্বয়ংক্রিয়ভাবে সেট করে দেব।"
            "mr" -> "आम्ही इंधन/EV खर्च आणि नफ्याचे लक्ष्य आपोआप सेट करू."
            "te" -> "ఇంధనం/EV ఖర్చు మరియు లాభ లక్ష్యాలను మేము ఆటోమేటిక్‌గా సెట్ చేస్తాము."
            "ta" -> "எரிபொருள்/EV செலவு மற்றும் லாப இலக்குகளை தானாக அமைப்போம்."
            "kn" -> "ಇಂಧನ/EV ವೆಚ್ಚ ಮತ್ತು ಲಾಭದ ಗುರಿಗಳನ್ನು ಸ್ವಯಂಚಾಲಿತವಾಗಿ ಹೊಂದಿಸುತ್ತೇವೆ."
            "ml" -> "ഇന്ധനം/EV ചെലവും ലാഭ ലക്ഷ്യങ്ങളും ഞങ്ങൾ ഓട്ടോമാറ്റിക്കായി സെറ്റ് ചെയ്യും."
            "gu" -> "અમે ઇંધણ/EV ખર્ચ અને નફાના લક્ષ્ય આપમેળે સેટ કરી દઈશું."
            "pa" -> "ਅਸੀਂ ਤੇਲ/EV ਖਰਚ ਅਤੇ ਮੁਨਾਫ਼ੇ ਦੇ ਟੀਚੇ ਆਪਣੇ ਆਪ ਸੈੱਟ ਕਰ ਦੇਵਾਂਗੇ।"
            else -> "We auto-fill exact fuel/EV costs and green profit targets for India."
        }
        3 -> when (lang) {
            "fr" -> "Tafer est 100 % lecture seule — il ne clique jamais à votre place."
            "hi" -> "Tafer सिर्फ़ ऑफ़र पढ़ता है — कभी अपने आप क्लिक नहीं करता।"
            "bn" -> "Tafer শুধু অফার পড়ে — কখনো নিজে ক্লিক করে না।"
            "mr" -> "Tafer फक्त ऑफर वाचतो — कधीही स्वतः क्लिक करत नाही."
            "te" -> "Tafer ఆఫర్లను మాత్రమే చదువుతుంది — ఎప్పుడూ స్వయంగా క్లిక్ చేయదు."
            "ta" -> "Tafer சவாரிகளை மட்டுமே படிக்கும் — தானாக கிளிக் செய்யாது."
            "kn" -> "Tafer ಕೇವಲ ಓದುತ್ತದೆ — ಎಂದಿಗೂ ತಾನೇ ಕ್లిಕ್ ಮಾಡುವುದಿಲ್ಲ."
            "ml" -> "Tafer ഓഫറുകൾ വായിക്കുക മാത്രമേ ചെയ്യൂ — ഒരിക്കലും സ്വയം ക്ലിക്ക് ചെയ്യില്ല."
            "gu" -> "Tafer ફક્ત ઓફર વાંચે છે — ક્યારેય જાતે ક્લિક કરતું નથી."
            "pa" -> "Tafer ਸਿਰਫ਼ ਆਫਰ ਪੜ੍ਹਦਾ ਹੈ — ਕਦੇ ਆਪਣੇ ਆਪ ਕਲਿੱਕ ਨਹੀਂ ਕਰਦਾ।"
            else -> "Tafer is 100% read-only — it reads offers and NEVER clicks for you."
        }
        else -> when (lang) {
            "fr" -> "Quand une offre Uber/Rapido apparaît sur Maps, regardez la couleur et le son :"
            "hi" -> "Google Maps पर Uber या Rapido ऑफ़र आने पर रंग और आवाज़ देखें:"
            "bn" -> "Google Maps-এর উপর Uber বা Rapido অফার এলে রঙ দেখুন:"
            "mr" -> "Google Maps वर Uber किंवा Rapido ऑफर आल्यावर रंग पहा:"
            "te" -> "Google Maps పై Uber లేదా Rapido ఆఫర్ వచ్చినప్పుడు రంగు చూడండి:"
            "ta" -> "Google Maps மேல் Uber/Rapido சவாரி வரும்போது நிறத்தைப் பார்க்கவும்:"
            "kn" -> "Google Maps ಮೇಲೆ Uber/Rapido ಆಫರ್ ಬಂದಾಗ ಬಣ್ಣ ನೋಡಿ:"
            "ml" -> "Google Maps-ന് മുകളിൽ Uber/Rapido ഓഫർ വരുമ്പോൾ നിറം നോക്കൂ:"
            "gu" -> "Google Maps પર Uber કે Rapido ઓફર આવે ત્યારે રંગ જુઓ:"
            "pa" -> "Google Maps ਉੱਤੇ Uber ਜਾਂ Rapido ਆਫਰ ਆਉਣ ਤੇ ਰੰਗ ਦੇਖੋ:"
            else -> "When an Uber or Rapido ride pops up over Google Maps, check the color & chime:"
        }
    }

    fun onbNextBtn(lang: String, step: Int, isEditMode: Boolean) = when (step) {
        1 -> when (lang) {
            "fr" -> "Suivant : Véhicule →"
            "hi" -> "आगे: वाहन चुनें →"
            "bn" -> "পরবর্তী: গাড়ি বেছে নিন →"
            "mr" -> "पुढे: वाहन निवडा →"
            "te" -> "తర్వాత: వాహనం ఎంచుకోండి →"
            "ta" -> "அடுத்து: வாகனம் தேர்வு →"
            "kn" -> "ಮುಂದೆ: ವಾಹನ ಆಯ್ಕೆಮಾಡಿ →"
            "ml" -> "അടുത്തത്: വാഹനം തിരഞ്ഞെടുക്കുക →"
            "gu" -> "આગળ: વાહન પસંદ કરો →"
            "pa" -> "ਅੱਗੇ: ਵਾਹਨ ਚੁਣੋ →"
            else -> "Next: Choose Vehicle →"
        }
        2 -> if (isEditMode) {
            when (lang) {
                "fr" -> "Enregistrer le véhicule ✓"
                "hi" -> "वाहन सेव करें ✓"
                "bn" -> "গাড়ি সেভ করুন ✓"
                "mr" -> "वाहन सेव्ह करा ✓"
                "te" -> "వాహనం సేవ్ చేయండి ✓"
                "ta" -> "வாகனத்தைச் சேமி ✓"
                "kn" -> "ವಾಹನ ಉಳಿಸಿ ✓"
                "ml" -> "വാഹനം സേവ് ചെയ്യുക ✓"
                "gu" -> "વાહન સેવ કરો ✓"
                "pa" -> "ਵਾਹਨ ਸੇਵ ਕਰੋ ✓"
                else -> "Save Vehicle & Apply Stats"
            }
        } else {
            when (lang) {
                "fr" -> "Suivant : Autorisations →"
                "hi" -> "आगे: अनुमतियाँ चालू करें →"
                "bn" -> "পরবর্তী: অনুমতি চালু করুন →"
                "mr" -> "पुढे: परवानग्या सुरू करा →"
                "te" -> "తర్వాత: అనుమతులు →"
                "ta" -> "அடுத்து: அனுமதிகள் →"
                "kn" -> "ಮುಂದೆ: ಅನುಮತಿಗಳು →"
                "ml" -> "അടുത്തത്: അനുമതികൾ →"
                "gu" -> "આગળ: પરવાનગીઓ →"
                "pa" -> "ਅੱਗੇ: ਇਜਾਜ਼ਤਾਂ →"
                else -> "Next: Enable Permissions →"
            }
        }
        3 -> if (isEditMode) {
            when (lang) {
                "fr" -> "Terminé ✓"
                "hi" -> "पूरा हुआ ✓"
                "bn" -> "সম্পন্ন ✓"
                "mr" -> "पूर्ण झाले ✓"
                "te" -> "పూర్తయింది ✓"
                "ta" -> "முடிந்தது ✓"
                "kn" -> "ಮುಗಿಯಿತು ✓"
                "ml" -> "പൂർത്തിയായി ✓"
                "gu" -> "પૂર્ણ થયું ✓"
                "pa" -> "ਪੂਰਾ ਹੋਇਆ ✓"
                else -> "Done"
            }
        } else {
            when (lang) {
                "fr" -> "Suivant : Guide couleurs →"
                "hi" -> "आगे: रंग कैसे काम करते हैं →"
                "bn" -> "পরবর্তী: রঙের অর্থ →"
                "mr" -> "पुढे: रंगांचा अर्थ →"
                "te" -> "తర్వాత: రంగుల వివరాలు →"
                "ta" -> "அடுத்து: நிறங்களின் அர்த்தம் →"
                "kn" -> "ಮುಂದೆ: ಬಣ್ಣಗಳ ಮಾಹಿತಿ →"
                "ml" -> "അടുത്തത്: നിറങ്ങളുടെ അർത്ഥം →"
                "gu" -> "આગળ: રંગો કેવી રીતે કામ કરે છે →"
                "pa" -> "ਅੱਗੇ: ਰੰਗਾਂ ਦਾ ਮਤਲਬ →"
                else -> "Next: How Colors Work →"
            }
        }
        else -> when (lang) {
            "fr" -> "Commencer →"
            "hi" -> "ड्राइविंग शुरू करें →"
            "bn" -> "ড্রাইভিং শুরু করুন →"
            "mr" -> "ड्रायव्हिंग सुरू करा →"
            "te" -> "డ్రైవింగ్ ప్రారంభించండి →"
            "ta" -> "ஓட்டத் தொடங்குங்கள் →"
            "kn" -> "ಡ್ರೈವಿಂಗ್ ಪ್ರಾರಂಭಿಸಿ →"
            "ml" -> "ഡ്രൈവിംഗ് തുടങ്ങുക →"
            "gu" -> "ડ્રાઇવિંગ શરૂ કરો →"
            "pa" -> "ਡਰਾਈਵਿੰਗ ਸ਼ੁਰੂ ਕਰੋ →"
            else -> "Start Driving →"
        }
    }

    fun onbBackBtn(lang: String, cancel: Boolean) = if (cancel) {
        when (lang) {
            "fr" -> "Annuler"
            "hi" -> "रद्द करें"
            "bn" -> "বাতিল"
            "mr" -> "रद्द करा"
            "te" -> "రద్దు"
            "ta" -> "ரத்து"
            "kn" -> "ರದ್ದು"
            "ml" -> "റദ്ദാക്കുക"
            "gu" -> "રદ કરો"
            "pa" -> "ਰੱਦ ਕਰੋ"
            else -> "Cancel"
        }
    } else {
        when (lang) {
            "fr" -> "← Retour"
            "hi" -> "← पीछे"
            "bn" -> "← পিছনে"
            "mr" -> "← मागे"
            "te" -> "← వెనుకకు"
            "ta" -> "← பின்"
            "kn" -> "← ಹಿಂದೆ"
            "ml" -> "← പിന്നിലേക്ക്"
            "gu" -> "← પાછળ"
            "pa" -> "← ਪਿੱਛੇ"
            else -> "← Back"
        }
    }
}
