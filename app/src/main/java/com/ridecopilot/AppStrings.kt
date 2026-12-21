package com.ridecopilot

import java.util.Locale
import kotlin.math.roundToInt

data class LanguageOption(val code: String, val label: String)

object AppStrings {

    val SUPPORTED_LANGUAGES: List<LanguageOption> = listOf(
        LanguageOption("en", "English"),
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

    fun normalizeLang(code: String): String {
        val lower = code.trim().lowercase()
        return if (SUPPORTED_LANGUAGES.any { it.code == lower }) lower else "en"
    }

    fun ttsLocale(lang: String): Locale = when (lang) {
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

    fun verdictHeadlineWord(lang: String, verdict: DecisionVerdict): String = when (verdict) {
        DecisionVerdict.ACCEPT -> when (lang) {
            "hi" -> "लें (ACCEPT)"
            "bn" -> "নিন (ACCEPT)"
            "mr" -> "घ्या (ACCEPT)"
            "te" -> "తీసుకోండి"
            "ta" -> "ஏற்கவும்"
            "kn" -> "ತೆಗೆದುಕೊಳ್ಳಿ"
            "ml" -> "എടുക്കാം"
            "gu" -> "લો (ACCEPT)"
            "pa" -> "ਲਓ (ACCEPT)"
            else -> "ACCEPT"
        }
        DecisionVerdict.MAYBE -> when (lang) {
            "hi" -> "सोचें (MAYBE)"
            "bn" -> "ভাবুন (MAYBE)"
            "mr" -> "विचार करा"
            "te" -> "ఆలోచించండి"
            "ta" -> "யோசிக்கவும்"
            "kn" -> "ಪರಿಗಣಿಸಿ"
            "ml" -> "ആലോചിക്കാം"
            "gu" -> "વિચારો"
            "pa" -> "ਸੋਚੋ (MAYBE)"
            else -> "MAYBE"
        }
        DecisionVerdict.DECLINE -> when (lang) {
            "hi" -> "छोड़ें (SKIP)"
            "bn" -> "বাদ দিন"
            "mr" -> "सोडा (SKIP)"
            "te" -> "వదిలేయండి"
            "ta" -> "தவிர்க்கவும்"
            "kn" -> "ಬಿಡಿ (SKIP)"
            "ml" -> "ഒഴിവാക്കാം"
            "gu" -> "છોડો (SKIP)"
            "pa" -> "ਛੱਡੋ (SKIP)"
            else -> "DECLINE"
        }
    }

    fun metricNetPerKm(lang: String) = when (lang) {
        "hi" -> "नेट / किमी"
        "bn" -> "নিট / কিমি"
        "mr" -> "निव्वळ / किमी"
        "te" -> "నెట్ / కిమీ"
        "ta" -> "நிகர / கிமீ"
        "kn" -> "ನೆಟ್ / ಕಿಮೀ"
        "ml" -> "നെറ്റ് / കിമീ"
        "gu" -> "નેટ / કિમી"
        "pa" -> "ਨੈੱਟ / ਕਿਮੀ"
        else -> "Net / km"
    }

    fun metricNetPerHour(lang: String) = when (lang) {
        "hi" -> "नेट / घंटा"
        "bn" -> "নিট / ঘণ্টা"
        "mr" -> "निव्वळ / तास"
        "te" -> "నెట్ / గం"
        "ta" -> "நிகர / மணி"
        "kn" -> "ನೆಟ್ / ಗಂಟೆ"
        "ml" -> "നെറ്റ് / മണിക്കൂർ"
        "gu" -> "નેટ / કલાક"
        "pa" -> "ਨੈੱਟ / ਘੰਟਾ"
        else -> "Net / hr"
    }

    fun metricDistance(lang: String) = when (lang) {
        "hi" -> "दूरी"
        "bn" -> "দূরত্ব"
        "mr" -> "अंतर"
        "te" -> "దూరం"
        "ta" -> "தூரம்"
        "kn" -> "ದೂರ"
        "ml" -> "ദൂരം"
        "gu" -> "અંતર"
        "pa" -> "ਦੂਰੀ"
        else -> "Distance"
    }

    fun rideLoggedToast(lang: String) = when (lang) {
        "hi" -> "राइड आज की कमाई में सेव हो गई ✓"
        "bn" -> "রাইড আজকের আয়ে সেভ হয়েছে ✓"
        "mr" -> "राइड आजच्या कमाईत सेव्ह झाली ✓"
        "te" -> "రైడ్ నేటి సంపాదనలో సేవ్ అయింది ✓"
        "ta" -> "சவாரி இன்றைய வருமானத்தில் சேமிக்கப்பட்டது ✓"
        "kn" -> "ರೈಡ್ ಇಂದಿನ ಗಳಿಕೆಯಲ್ಲಿ ಸೇವ್ ಆಗಿದೆ ✓"
        "ml" -> "റൈഡ് ഇന്നത്തെ വരുമാനത്തിൽ സേവ് ചെയ്തു ✓"
        "gu" -> "રાઇડ આજની કમાણીમાં સેવ થઈ ✓"
        "pa" -> "ਰਾਈਡ ਅੱਜ ਦੀ ਕਮਾਈ ਵਿੱਚ ਸੇਵ ਹੋ ਗਈ ✓"
        else -> "Ride logged to Dashboard ✓"
    }

    fun destSectionTitle(lang: String) = when (lang) {
        "hi" -> "गंतव्य (Google Maps से ऑटो)"
        "bn" -> "গন্তব্য (Google Maps থেকে অটো)"
        "mr" -> "गंतव्य (Google Maps वरून ऑटो)"
        "te" -> "గమ్యం (Google Maps నుండి ఆటో)"
        "ta" -> "இலக்கு (Google Maps-இல் இருந்து)"
        "kn" -> "ಗಮ್ಯಸ್ಥಾನ (Google Maps ನಿಂದ ಆಟೋ)"
        "ml" -> "ലക്ഷ്യസ്ഥാനം (Google Maps-ൽ നിന്ന്)"
        "gu" -> "ગંતવ્ય (Google Maps થી ઓટો)"
        "pa" -> "ਮੰਜ਼ਿਲ (Google Maps ਤੋਂ ਆਟੋ)"
        else -> "Destination (auto-filled from Google Maps)"
    }

    fun destHint(lang: String) = when (lang) {
        "hi" -> "कहाँ जा रहे हैं? (Maps से ऑटो)"
        "bn" -> "কোথায় যাচ্ছেন? (Maps থেকে অটো)"
        "mr" -> "कुठे जात आहात? (Maps वरून ऑटो)"
        "te" -> "ఎక్కడికి వెళ్తున్నారు? (Maps నుండి ఆటో)"
        "ta" -> "எங்கே செல்கிறீர்கள்? (Maps-இல் இருந்து)"
        "kn" -> "ಎಲ್ಲಿಗೆ ಹೋಗುತ್ತಿದ್ದೀರಿ? (Maps ನಿಂದ ಆಟೋ)"
        "ml" -> "എവിടേക്കാണ് പോകുന്നത്? (Maps-ൽ നിന്ന്)"
        "gu" -> "ક્યાં જઈ રહ્યા છો? (Maps થી ઓટો)"
        "pa" -> "ਕਿੱਥੇ ਜਾ ਰਹੇ ਹੋ? (Maps ਤੋਂ ਆਟੋ)"
        else -> "Where to? (auto from Maps)"
    }

    fun btnSetDest(lang: String) = when (lang) {
        "hi" -> "सेट"
        "bn" -> "সেট"
        "mr" -> "सेट"
        "te" -> "సెట్"
        "ta" -> "அமை"
        "kn" -> "ಸೆಟ್"
        "ml" -> "സെറ്റ്"
        "gu" -> "સેટ"
        "pa" -> "ਸੈੱਟ"
        else -> "Set"
    }

    fun chipAll(lang: String) = when (lang) {
        "hi" -> "सभी"
        "bn" -> "সব"
        "mr" -> "सर्व"
        "te" -> "అన్నీ"
        "ta" -> "அனைத்தும்"
        "kn" -> "ಎಲ್ಲಾ"
        "ml" -> "എല്ലാം"
        "gu" -> "બધા"
        "pa" -> "ਸਾਰੇ"
        else -> "All"
    }

    fun simAccept(lang: String) = when (lang) {
        "hi" -> "लें"
        "bn" -> "নিন"
        "mr" -> "घ्या"
        "te" -> "తీసుకోండి"
        "ta" -> "ஏற்கவும்"
        "kn" -> "ತೆಗೆದುಕೊಳ್ಳಿ"
        "ml" -> "എടുക്കാം"
        "gu" -> "લો"
        "pa" -> "ਲਓ"
        else -> "Accept"
    }

    fun simMaybe(lang: String) = when (lang) {
        "hi" -> "सोचें"
        "bn" -> "ভাবুন"
        "mr" -> "विचार करा"
        "te" -> "ఆలోచించండి"
        "ta" -> "யோசிக்கவும்"
        "kn" -> "ಪರಿಗಣಿಸಿ"
        "ml" -> "ആലോചിക്കാം"
        "gu" -> "વિચારો"
        "pa" -> "ਸੋਚੋ"
        else -> "Maybe"
    }

    fun simSkip(lang: String) = when (lang) {
        "hi" -> "छोड़ें"
        "bn" -> "বাদ দিন"
        "mr" -> "सोडा"
        "te" -> "వదిలేయండి"
        "ta" -> "தவிர்க்கவும்"
        "kn" -> "ಬಿಡಿ"
        "ml" -> "ഒഴിവാക്കാം"
        "gu" -> "છોડો"
        "pa" -> "ਛੱਡੋ"
        else -> "Skip"
    }

    fun chipLogged(lang: String) = when (lang) {
        "hi" -> "सेव किए"
        "bn" -> "সেভ করা"
        "mr" -> "सेव्ह केलेले"
        "te" -> "సేవ్ చేసినవి"
        "ta" -> "சேமித்தவை"
        "kn" -> "ಸೇವ್ ಮಾಡಿದವು"
        "ml" -> "സേവ് ചെയ്തവ"
        "gu" -> "સેવ કરેલ"
        "pa" -> "ਸੇਵ ਕੀਤੇ"
        else -> "Logged"
    }

    fun alertFilterGoodOnly(lang: String) = when (lang) {
        "hi" -> "लें + सोचें"
        "bn" -> "নিন + ভাবুন"
        "mr" -> "घ्या + विचार"
        "te" -> "తీసుకో + ఆలోచించు"
        "ta" -> "ஏற்க + யோசி"
        "kn" -> "ತೆಗೆದುಕೊಳ್ಳಿ + ಪರಿಗಣಿಸಿ"
        "ml" -> "എടുക്കാം + ആലോചിക്കാം"
        "gu" -> "લો + વિચારો"
        "pa" -> "ਲਓ + ਸੋਚੋ"
        else -> "Accept + Maybe"
    }

    fun alertFilterGreenOnly(lang: String) = when (lang) {
        "hi" -> "सिर्फ़ लें"
        "bn" -> "শুধু নিন"
        "mr" -> "फक्त घ्या"
        "te" -> "మంచివి మాత్రమే"
        "ta" -> "நல்லவை மட்டும்"
        "kn" -> "ಒಳ್ಳೆಯದು ಮಾತ್ರ"
        "ml" -> "നല്ലവ മാത്രം"
        "gu" -> "ફક્ત સારી"
        "pa" -> "ਸਿਰਫ਼ ਵਧੀਆ"
        else -> "Accept only"
    }

    fun alertFilterDesc(lang: String, mode: String) = when (mode) {
        "GREEN_ONLY" -> when (lang) {
            "hi" -> "शांत मोड: सिर्फ़ अच्छी (ACCEPT) राइड्स पर बैनर और आवाज़।"
            "bn" -> "নীরব মোড: শুধু ভালো (ACCEPT) রাইডে ব্যানার ও সাউন্ড।"
            "mr" -> "शांत मोड: फक्त चांगल्या (ACCEPT) राइड्सवर बॅनर आणि आवाज."
            "te" -> "నిశ్శబ్ద మోడ్: మంచి (ACCEPT) రైడ్‌లకు మాత్రమే అలర్ట్."
            "ta" -> "அமைதி பயன்முறை: நல்ல (ACCEPT) சவாரிகளுக்கு மட்டும் அறிவிப்பு."
            "kn" -> "ಶಾಂತ ಮೋಡ್: ಒಳ್ಳೆಯ (ACCEPT) ರೈಡ್‌ಗಳಿಗೆ ಮಾತ್ರ ಅಲರ್ಟ್."
            "ml" -> "ശാന്ത മോഡ്: നല്ല (ACCEPT) റൈഡുകൾക്ക് മാത്രം അലർട്ട്."
            "gu" -> "શાંત મોડ: ફક્ત સારી (ACCEPT) રાઇડ્સ માટે બેનર અને અવાજ."
            "pa" -> "ਸ਼ਾਂਤ ਮੋਡ: ਸਿਰਫ਼ ਵਧੀਆ (ACCEPT) ਰਾਈਡਾਂ ਲਈ ਬੈਨਰ ਅਤੇ ਆਵਾਜ਼।"
            else -> "Quiet mode: only HUD & chime for ACCEPT rides."
        }
        "GOOD_ONLY" -> when (lang) {
            "hi" -> "खराब राइड्स छुपाएँ: ACCEPT और MAYBE पर बैनर और आवाज़।"
            "bn" -> "খারাপ রাইড লুকান: ACCEPT ও MAYBE রাইডে অ্যালার্ট।"
            "mr" -> "वाईट राइड्स लपवा: ACCEPT आणि MAYBE वर बॅनर आणि आवाज."
            "te" -> "తక్కువ లాభం రైడ్‌లను దాచండి: ACCEPT మరియు MAYBE మాత్రమే."
            "ta" -> "மோசமான சவாரிகளை மறை: ACCEPT மற்றும் MAYBE மட்டும்."
            "kn" -> "ಕಡಿಮೆ ಲಾಭದ ರೈಡ್ ಮರೆಮಾಡಿ: ACCEPT ಮತ್ತು MAYBE ಮಾತ್ರ."
            "ml" -> "കുറഞ്ഞ ലാഭമുള്ളവ മറയ്ക്കുക: ACCEPT, MAYBE മാത്രം."
            "gu" -> "ખરાબ રાઇડ્સ છુપાવો: ACCEPT અને MAYBE માટે જ એલર્ટ."
            "pa" -> "ਮਾੜੀਆਂ ਰਾਈਡਾਂ ਛੁਪਾਓ: ACCEPT ਅਤੇ MAYBE ਲਈ ਹੀ ਅਲਰਟ।"
            else -> "Hides bad rides: HUD & chime for ACCEPT and MAYBE."
        }
        else -> when (lang) {
            "hi" -> "हर राइड ऑफ़र पर बैनर दिखाता है और आवाज़ बजाता है।"
            "bn" -> "প্রতিটি রাইড অফারে ব্যানার ও সাউন্ড দেখায়।"
            "mr" -> "प्रत्येक राइड ऑफरवर बॅनर आणि आवाज दाखवतो."
            "te" -> "ప్రతి రైడ్ ఆఫర్‌కు కార్డ్ మరియు శబ్దం చూపిస్తుంది."
            "ta" -> "ஒவ்வொரு சவாரிக்கும் கார்டு மற்றும் ஒலி காட்டும்."
            "kn" -> "ಪ್ರತಿ ರೈಡ್ ಆಫರ್‌ಗೆ ಕಾರ್ಡ್ ಮತ್ತು ಶಬ್ದ ತೋರಿಸುತ್ತದೆ."
            "ml" -> "എല്ലാ റൈഡ് ഓഫറിലും കാർഡും ശബ്ദവും കാണിക്കും."
            "gu" -> "દરેક રાઇડ ઓફર પર બેનર અને અવાજ બતાવે છે."
            "pa" -> "ਹਰ ਰਾਈਡ ਆਫਰ ਉੱਤੇ ਬੈਨਰ ਅਤੇ ਆਵਾਜ਼ ਦਿਖਾਉਂਦਾ ਹੈ।"
            else -> "Shows HUD & plays chime for every ride offer (Accept / Maybe / Skip)."
        }
    }

    fun lastDecisionTitle(lang: String) = when (lang) {
        "hi" -> "आख़िरी निर्णय"
        "bn" -> "শেষ সিদ্ধান্ত"
        "mr" -> "शेवटचा निर्णय"
        "te" -> "చివరి నిర్ణయం"
        "ta" -> "கடைசி முடிவு"
        "kn" -> "ಕೊನೆಯ ನಿರ್ಧಾರ"
        "ml" -> "അവസാന തീരുമാനം"
        "gu" -> "છેલ્લો નિર્ણય"
        "pa" -> "ਆਖਰੀ ਫੈਸਲਾ"
        else -> "Last decision"
    }

    fun restrictedSettingsTip(lang: String) = when (lang) {
        "hi" -> "Android 13+ टिप: यदि Accessibility बंद दिख रहा है ('Restricted setting'), तो App Info खोलें → ऊपर ⋮ मेनू दबाएँ → 'Allow restricted settings' ऑन करें।"
        "bn" -> "Android 13+ টিপ: Accessibility বন্ধ থাকলে ('Restricted setting'), নিচের App Info খুলুন → ⋮ মেনু → 'Allow restricted settings' চালু করুন।"
        "mr" -> "Android 13+ टीप: Accessibility बंद दिसल्यास ('Restricted setting'), App Info उघडा → ⋮ मेनू → 'Allow restricted settings' सुरू करा."
        "te" -> "Android 13+ చిట్కా: Accessibility ఆఫ్‌లో ఉంటే ('Restricted setting'), App Info తెరవండి → ⋮ మెనూ → 'Allow restricted settings' ఆన్ చేయండి."
        "ta" -> "Android 13+ குறிப்பு: Accessibility முடக்கப்பட்டிருந்தால், App Info திறந்து → ⋮ மெனு → 'Allow restricted settings' இயக்கவும்."
        "kn" -> "Android 13+ ಸಲಹೆ: Accessibility ಆಫ್ ಆಗಿದ್ದರೆ, App Info ತೆರೆಯಿರಿ → ⋮ ಮೆನು → 'Allow restricted settings' ಆನ್ ಮಾಡಿ."
        "ml" -> "Android 13+ ടിപ്പ്: Accessibility ഓഫാണെങ്കിൽ, App Info തുറക്കുക → ⋮ മെനു → 'Allow restricted settings' ഓൺ ചെയ്യുക."
        "gu" -> "Android 13+ ટિપ: Accessibility બંધ દેખાય તો App Info ખોલો → ⋮ મેનુ → 'Allow restricted settings' ચાલુ કરો."
        "pa" -> "Android 13+ ਟਿਪ: ਜੇ Accessibility ਬੰਦ ਹੈ, ਤਾਂ App Info ਖੋਲ੍ਹੋ → ⋮ ਮੀਨੂ → 'Allow restricted settings' ਚਾਲੂ ਕਰੋ।"
        else -> "Android 13+ Beta Tip: If Accessibility is greyed out ('Restricted setting'), tap Open App Info below → tap ⋮ (top-right) → 'Allow restricted settings'."
    }

    fun btnOpenAppInfo(lang: String) = when (lang) {
        "hi" -> "App Info खोलें (Android 13+ अनलॉक)"
        "bn" -> "App Info খুলুন (Android 13+ আনলক)"
        "mr" -> "App Info उघडा (Android 13+ अनलॉक)"
        "te" -> "App Info తెరవండి (Android 13+ అన్‌లాక్)"
        "ta" -> "App Info திறக்கவும் (Android 13+)"
        "kn" -> "App Info ತೆರೆಯಿರಿ (Android 13+)"
        "ml" -> "App Info തുറക്കുക (Android 13+)"
        "gu" -> "App Info ખોલો (Android 13+ અનલોક)"
        "pa" -> "App Info ਖੋਲ੍ਹੋ (Android 13+)"
        else -> "Open App Info (Unlock Restricted Settings)"
    }

    fun tabDashboard(lang: String) = when (lang) {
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

    fun tabFeedback(lang: String) = when (lang) {
        "hi" -> "मदद"
        "bn" -> "সাহায্য"
        "mr" -> "मदत"
        "te" -> "సహాయం"
        "ta" -> "உதவி"
        "kn" -> "ಸಹಾಯ"
        "ml" -> "സഹായം"
        "gu" -> "મદદ"
        "pa" -> "ਮਦਦ"
        else -> "Support"
    }

    fun heroStatusOn(lang: String) = when (lang) {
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
        "hi" -> "Tafer चालू है · Uber, Rapido और Maps"
        "bn" -> "Tafer চালু · Uber, Rapido ও Maps"
        "mr" -> "Tafer सुरू आहे · Uber, Rapido आणि Maps"
        "te" -> "Tafer యాక్టివ్ · Uber, Rapido & Maps"
        "ta" -> "Tafer இயக்கத்தில் · Uber, Rapido & Maps"
        "kn" -> "Tafer ಸಕ್ರಿಯವಾಗಿದೆ · Uber, Rapido & Maps"
        "ml" -> "Tafer സജീവമാണ് · Uber, Rapido & Maps"
        "gu" -> "Tafer ચાલુ છે · Uber, Rapido અને Maps"
        "pa" -> "Tafer ਚਾਲੂ ਹੈ · Uber, Rapido ਅਤੇ Maps"
        else -> "TAFER ACTIVE · Watching Uber, Rapido & Maps"
    }

    fun copilotPaused(lang: String) = when (lang) {
        "hi" -> "Tafer रुका हुआ है"
        "bn" -> "Tafer বন্ধ আছে"
        "mr" -> "Tafer थांबवले आहे"
        "te" -> "Tafer ఆపబడింది"
        "ta" -> "Tafer இடைநிறுத்தப்பட்டது"
        "kn" -> "Tafer ವಿರಾಮದಲ್ಲಿದೆ"
        "ml" -> "Tafer നിർത്തിവച്ചു"
        "gu" -> "Tafer બંધ છે"
        "pa" -> "Tafer ਰੁਕਿਆ ਹੋਇਆ ਹੈ"
        else -> "TAFER PAUSED"
    }

    fun copilotPausedDesc(lang: String) = when (lang) {
        "hi" -> "लाइव अलर्ट के लिए ऊपर दबाएँ या सेटिंग्स में 'Tafer enabled' ऑन करें।"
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
        "hi" -> "सेटअप अधूरा ($count/3 अनुमतियाँ)"
        "bn" -> "সেটআপ অসম্পূর্ণ ($count/3 অনুমতি)"
        "mr" -> "सेटअप अपूर्ण ($count/3 परवानग्या)"
        "te" -> "సెటప్ అసంపూర్ణం ($count/3 అనుమతులు)"
        "ta" -> "அமைப்பு முழுமையடையவில்லை ($count/3 அனுமதிகள்)"
        "kn" -> "ಸೆಟಪ್ ಅಪೂರ್ಣ ($count/3 ಅನುಮತಿಗಳು)"
        "ml" -> "സെറ്റപ്പ് അപൂർണ്ണം ($count/3 അനുമതികൾ)"
        "gu" -> "સેટઅપ અધૂરું ($count/3 પરવાનગીઓ)"
        "pa" -> "ਸੈੱਟਅੱਪ ਅਧੂਰਾ ($count/3 ਇਜਾਜ਼ਤਾਂ)"
        else -> "SETUP INCOMPLETE ($count/3 permissions enabled)"
    }

    fun setupIncompleteDesc(lang: String) = when (lang) {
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
        "hi" -> "एक्सेस रुका हुआ है"
        "bn" -> "অ্যাক্সেস বন্ধ আছে"
        "mr" -> "प्रवेश थांबवला आहे"
        "te" -> "యాక్సెస్ నిలిపివేయబడింది"
        "ta" -> "அணுகல் நிறுத்தப்பட்டது"
        "kn" -> "ಪ್ರವೇಶ ನಿಲ್ಲಿಸಲಾಗಿದೆ"
        "ml" -> "ആക്സസ് നിർത്തിവച്ചു"
        "gu" -> "એક્સેસ બંધ છે"
        "pa" -> "ਐਕਸੈੱਸ ਰੋਕਿਆ ਗਿਆ ਹੈ"
        else -> "ACCESS PAUSED"
    }

    fun mapsWaiting(lang: String) = when (lang) {
        "hi" -> "Google Maps: अभी कोई रूट नहीं — नेविगेशन शुरू करें"
        "bn" -> "Google Maps: কোনো রুট চালু নেই — নেভিগেশন শুরু করুন"
        "mr" -> "Google Maps: कोणताही मार्ग नाही — नेव्हिगेशन सुरू करा"
        "te" -> "Google Maps: యాక్టివ్ రూట్ లేదు — నావిగేషన్ ప్రారంభించండి"
        "ta" -> "Google Maps: பாதை இல்லை — வழிசெலுத்தலைத் தொடங்குங்கள்"
        "kn" -> "Google Maps: ಸಕ್ರಿಯ ರೂಟ್ ಇಲ್ಲ — ನ್ಯಾವಿಗೇಷನ್ ಪ್ರಾರಂಭಿಸಿ"
        "ml" -> "Google Maps: റൂട്ട് ഇല്ല — നാവിഗേഷൻ ആരംഭിക്കുക"
        "gu" -> "Google Maps: કોઈ રૂટ નથી — નેવિગેશન શરૂ કરો"
        "pa" -> "Google Maps: ਕੋਈ ਰੂਟ ਨਹੀਂ — ਨੈਵੀਗੇਸ਼ਨ ਸ਼ੁਰੂ ਕਰੋ"
        else -> "Google Maps: No active route yet — start navigation in Google Maps"
    }

    fun gpsLocked(lang: String) = when (lang) {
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
        "hi" -> "फ़िल्टर: $filterLabel · अधिकतम दूरी ≤ $maxKm km (≤ $maxMin min)"
        "bn" -> "ফিল্টার: $filterLabel · সর্বোচ্চ দূরত্ব ≤ $maxKm km (≤ $maxMin min)"
        "mr" -> "फिल्टर: $filterLabel · कमाल अंतर ≤ $maxKm km (≤ $maxMin min)"
        "te" -> "ఫిల్టర్: $filterLabel · గరిష్ట దూరం ≤ $maxKm km (≤ $maxMin min)"
        "ta" -> "வடிகட்டி: $filterLabel · அதிகபட்ச தூரம் ≤ $maxKm km (≤ $maxMin min)"
        "kn" -> "ಫಿಲ್ಟರ್: $filterLabel · ಗರಿಷ್ಠ ದೂರ ≤ $maxKm km (≤ $maxMin min)"
        "ml" -> "ഫിൽട്ടർ: $filterLabel · പരമാവധി ദൂരം ≤ $maxKm km (≤ $maxMin min)"
        "gu" -> "ફિલ્ટર: $filterLabel · મહત્તમ અંતર ≤ $maxKm km (≤ $maxMin min)"
        "pa" -> "ਫਿਲਟਰ: $filterLabel · ਵੱਧ ਤੋਂ ਵੱਧ ਦੂਰੀ ≤ $maxKm km (≤ $maxMin min)"
        else -> "Filter: $filterLabel · Max detour ≤ $maxKm km (≤ $maxMin min) from Maps dest"
    }

    fun dashboardSectionTitle(lang: String) = when (lang) {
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
        "hi" -> "शुद्ध लाभ"
        "bn" -> "নিট লাভ"
        "mr" -> "निव्वळ नफा"
        "te" -> "నికర లాభం"
        "ta" -> "நிகர லாபம்"
        "kn" -> "ನಿವ್ವಳ ಲಾಭ"
        "ml" -> "അറ്റാദായം"
        "gu" -> "ચોખ્ખો નફો"
        "pa" -> "ਸ਼ੁੱਧ ਮੁਨਾਫ਼ਾ"
        else -> "NET PROFIT"
    }

    fun kpiAvgNetKm(lang: String) = when (lang) {
        "hi" -> "औसत नेट / किमी"
        "bn" -> "গড় নিট / কিমি"
        "mr" -> "सरासरी निव्वळ / किमी"
        "te" -> "సగటు నెట్ / కిమీ"
        "ta" -> "சராசரி நிகர / கிமீ"
        "kn" -> "ಸರಾಸರಿ ನೆಟ್ / ಕಿಮೀ"
        "ml" -> "ശരാശരി നെറ്റ് / കിമീ"
        "gu" -> "સરેરાશ નેટ / કિમી"
        "pa" -> "ਔਸਤ ਨੈੱਟ / ਕਿਮੀ"
        else -> "AVG NET / KM"
    }

    fun kpiAcceptedRides(lang: String) = when (lang) {
        "hi" -> "स्वीकृत राइड्स"
        "bn" -> "গৃহীত রাইড"
        "mr" -> "स्वीकारलेल्या राइड्स"
        "te" -> "అంగీకరించిన రైడ్స్"
        "ta" -> "ஏற்ற சவாரிகள்"
        "kn" -> "ಸ್ವೀಕರಿಸಿದ ರೈಡ್‌ಗಳು"
        "ml" -> "സ്വീകരിച്ച റൈഡുകൾ"
        "gu" -> "સ્વીકારેલી રાઇડ્સ"
        "pa" -> "ਮਨਜ਼ੂਰ ਰਾਈਡਾਂ"
        else -> "ACCEPTED RIDES"
    }

    fun kpiOffersFiltered(lang: String) = when (lang) {
        "hi" -> "फ़िल्टर किए ऑफ़र"
        "bn" -> "ফিল্টারকৃত অফার"
        "mr" -> "फिल्टर केलेल्या ऑफर"
        "te" -> "పరిశీలించిన ఆఫర్లు"
        "ta" -> "சோதித்த சவாரிகள்"
        "kn" -> "ಪರಿಶೀಲಿಸಿದ ಆಫರ್‌ಗಳು"
        "ml" -> "പരിശോധിച്ച ഓഫറുകൾ"
        "gu" -> "તपासेલી ઓફર"
        "pa" -> "ਜਾਂਚੇ ਆਫਰ"
        else -> "OFFERS SCREENED"
    }

    fun feedTitle(lang: String) = when (lang) {
        "hi" -> "लाइव ऑफ़र फ़ीड"
        "bn" -> "লাইভ অফার ফিড"
        "mr" -> "लाइव्ह ऑफर फीड"
        "te" -> "లైవ్ ఆఫర్ ఫीड్"
        "ta" -> "நேரடி சவாரி பட்டியல்"
        "kn" -> "ಲೈವ್ ಆಫರ್ ಫೀಡ್"
        "ml" -> "ലൈവ് ഓഫർ ഫീഡ്"
        "gu" -> "લાઇવ ઓફર ફીડ"
        "pa" -> "ਲਾਈਵ ਆਫਰ ਫੀਡ"
        else -> "Live Offer Feed"
    }

    fun quickTestLabel(lang: String) = when (lang) {
        "hi" -> "ऑफ़र टेस्ट:"
        "bn" -> "অফার টেস্ট:"
        "mr" -> "ऑफर तपासा:"
        "te" -> "ఆఫర్ టెస్ట్:"
        "ta" -> "சோதனை:"
        "kn" -> "ಟೆಸ್ಟ್:"
        "ml" -> "ടെസ്റ്റ്:"
        "gu" -> "ટેસ્ટ:"
        "pa" -> "ਟੈਸਟ:"
        else -> "Simulate:"
    }

    fun emptyTitle(lang: String) = when (lang) {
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
        "hi" -> "Google Maps के साथ Uber या Rapido खोलें — या ऊपर टेस्ट बटन दबाएँ।"
        "bn" -> "Google Maps-এর সাথে Uber বা Rapido খুলুন — অফারগুলো এখানে লাইভ দেখা যাবে।"
        "mr" -> "Google Maps सोबत Uber किंवा Rapido उघडा — ऑफर येथे लाइव्ह दिसतील."
        "te" -> "Google Maps తో Uber లేదా Rapido తెరవండి — ఆఫర్లు ఇక్కడ లైవ్‌లో కనిపిస్తాయి."
        "ta" -> "Google Maps உடன் Uber அல்லது Rapido திறக்கவும் — சவாரிகள் இங்கே நேரடியாகத் தெரியும்."
        "kn" -> "Google Maps ಜೊತೆ Uber ಅಥವಾ Rapido ತೆರೆಯಿರಿ — ಆಫರ್‌ಗಳು ಇಲ್ಲಿ ಲೈವ್ ಕಾಣಿಸುತ್ತವೆ."
        "ml" -> "Google Maps-നൊപ്പം Uber അല്ലെങ്കിൽ Rapido തുറക്കുക — ഓഫറുകൾ ഇവിടെ ലൈവ് കാണാം."
        "gu" -> "Google Maps સાથે Uber અથવા Rapido ખોલો — ઓફર અહીં લાઇવ દેખાશે."
        "pa" -> "Google Maps ਨਾਲ Uber ਜਾਂ Rapido ਖੋਲ੍ਹੋ — ਆਫਰ ਇੱਥੇ ਲਾਈਵ ਦਿਖਣਗੇ।"
        else -> "Open Uber or Rapido alongside Google Maps — or tap a Simulate button above."
    }

    fun verdictBadge(lang: String, verdict: String) = when (verdict) {
        "ACCEPT" -> when (lang) {
            "hi" -> "लें (ACCEPT)"
            "bn" -> "নিন (ACCEPT)"
            "mr" -> "घ्या (ACCEPT)"
            "te" -> "తీసుకోండి"
            "ta" -> "ஏற்கவும்"
            "kn" -> "ತೆಗೆದುಕೊಳ್ಳಿ"
            "ml" -> "എടുക്കാം"
            "gu" -> "લો (ACCEPT)"
            "pa" -> "ਲਓ (ACCEPT)"
            else -> "ACCEPT"
        }
        "MAYBE" -> when (lang) {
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
            "hi" -> "✓ सेव है"
            "bn" -> "✓ সেভ হয়েছে"
            "mr" -> "✓ सेव्ह केले"
            "te" -> "✓ సేవ్ అయింది"
            "ta" -> "✓ சேமிக்கப்பட்டது"
            "kn" -> "✓ ಸೇವ್ ಆಗಿದೆ"
            "ml" -> "✓ സേവ് ചെയ്തു"
            "gu" -> "✓ સેવ થયું"
            "pa" -> "✓ ਸੇਵ ਹੈ"
            else -> "✓ Logged"
        }
    } else {
        overlayLogBtn(lang)
    }

    fun settingsQuickTitle(lang: String) = when (lang) {
        "hi" -> "त्वरित नियंत्रण और अलर्ट"
        "bn" -> "দ্রুত নিয়ন্ত্রণ ও অ্যালার্ট"
        "mr" -> "जलद नियंत्रण आणि अलर्ट"
        "te" -> "త్వరిత నియంత్రణలు & అలర్ట్‌లు"
        "ta" -> "விரைவு கட்டுப்பாடுகள்"
        "kn" -> "ತ್ವರಿತ ನಿಯಂತ್ರಣಗಳು"
        "ml" -> "ദ്രുത നിയന്ത്രണങ്ങൾ"
        "gu" -> "ઝડપી નિયંત્રણો અને એલર્ટ"
        "pa" -> "ਤੇਜ਼ ਕੰਟਰੋਲ ਅਤੇ ਅਲਰਟ"
        else -> "Quick Controls & Alerts"
    }

    fun settingsProfileTitle(lang: String) = when (lang) {
        "hi" -> "भाषा और ड्राइवर प्रोफ़ाइल"
        "bn" -> "ভাষা ও ড্রাইভার প্রোফাইল"
        "mr" -> "भाषा आणि ड्रायव्हर प्रोफाइल"
        "te" -> "భాష & డ్రైవర్ ప్రొఫైల్"
        "ta" -> "மொழி & ஓட்டுநர் சுயவிவரம்"
        "kn" -> "ಭಾಷೆ ಮತ್ತು ಚಾಲಕರ ಪ್ರೊಫೈಲ್"
        "ml" -> "ഭാഷയും ഡ്രൈവർ പ്രൊഫൈലും"
        "gu" -> "ભાષા અને ડ્રાઇવર પ્રોફાઇલ"
        "pa" -> "ਭਾਸ਼ਾ ਅਤੇ ਡਰਾਈਵਰ ਪ੍ਰੋਫਾਈਲ"
        else -> "Language & Driver Profile"
    }

    fun settingsProfitTitle(lang: String) = when (lang) {
        "hi" -> "मुनाफ़ा नियम"
        "bn" -> "লাভের নিয়ম"
        "mr" -> "नफ्याचे नियम"
        "te" -> "లాభ నియమాలు"
        "ta" -> "லாப விதிகள்"
        "kn" -> "ಲಾಭದ ನಿಯಮಗಳು"
        "ml" -> "ലാഭ നിയമങ്ങൾ"
        "gu" -> "નફાના નિયમો"
        "pa" -> "ਮੁਨਾਫ਼ੇ ਦੇ ਨਿਯਮ"
        else -> "Profitability Rules"
    }

    fun settingsRouteTitle(lang: String) = when (lang) {
        "hi" -> "पिकअप और रूट सीमाएँ"
        "bn" -> "পিকআপ ও রুট সীমা"
        "mr" -> "पिकअप आणि मार्ग मर्यादा"
        "te" -> "పికప్ & రూట్ పరిమితులు"
        "ta" -> "பிக்கப் & பாதை வரம்புகள்"
        "kn" -> "ಪಿಕಪ್ ಮತ್ತು ರೂಟ್ ಮಿತಿಗಳು"
        "ml" -> "പിക്കപ്പ് & റൂട്ട് പരിധികൾ"
        "gu" -> "પિકઅપ અને રૂટ મર્યાદા"
        "pa" -> "ਪਿਕਅੱਪ ਅਤੇ ਰੂਟ ਸੀਮਾਵਾਂ"
        else -> "Pickup & Route Limits"
    }

    fun settingsPermissionsTitle(lang: String) = when (lang) {
        "hi" -> "अनुमतियाँ स्वास्थ्य जाँच"
        "bn" -> "অনুমতি যাচাই"
        "mr" -> "परवानग्या तपासणी"
        "te" -> "అనుమతుల తనిఖీ"
        "ta" -> "அனுமதிகள் சரிபார்ப்பு"
        "kn" -> "ಅನುಮತಿಗಳ ಪರಿಶೀಲನೆ"
        "ml" -> "അനുമതി പരിശോധന"
        "gu" -> "પરવાનગી ચકાસણી"
        "pa" -> "ਇਜਾਜ਼ਤਾਂ ਦੀ ਜਾਂਚ"
        else -> "Permissions Health Check"
    }

    // --- Support / Feedback tab (10 languages) ---

    fun feedbackTitle(lang: String) = when (lang) {
        "hi" -> "बीटा सहायता और चर्चा"
        "bn" -> "বিটা সাপোর্ট ও আলোচনা"
        "mr" -> "बीटा मदत आणि चर्चा"
        "te" -> "బీటా సహాయం & చర్చ"
        "ta" -> "பீட்டா உதவி & விவாதம்"
        "kn" -> "ಬೀಟಾ ಸಹಾಯ ಮತ್ತು ಚರ್ಚೆ"
        "ml" -> "ബീറ്റ സഹായവും ചർച്ചയും"
        "gu" -> "બીટા સપોર્ટ અને ચર્ચા"
        "pa" -> "ਬੀਟਾ ਸਹਾਇਤਾ ਅਤੇ ਚਰਚਾ"
        else -> "Beta Discussion & Support"
    }

    fun feedbackSubtitle(lang: String) = when (lang) {
        "hi" -> "सवाल पूछें, बग रिपोर्ट करें या सुझाव दें। हम हर संदेश पढ़ते हैं।"
        "bn" -> "প্রশ্ন করুন, বাগ জানান বা পরামর্শ দিন। আমরা প্রতিটি বার্তা পড়ি।"
        "mr" -> "प्रश्न विचारा, बग कळवा किंवा कल्पना सुचवा. आम्ही प्रत्येक संदेश वाचतो."
        "te" -> "ప్రశ్న అడగండి, బగ్ రిపోర్ట్ చేయండి లేదా సూచన ఇవ్వండి. మేము ప్రతి మెసేజ్ చదువుతాము."
        "ta" -> "கேள்வி கேளுங்கள், பிழை தெரிவிக்கவும் அல்லது ஆலோசனை கூறுங்கள். நாங்கள் அனைத்தையும் படிப்போம்."
        "kn" -> "ಪ್ರಶ್ನೆ ಕೇಳಿ, ಬಗ್ ವರದಿ ಮಾಡಿ ಅಥವಾ ಸಲಹೆ ನೀಡಿ. ನಾವು ಪ್ರತಿ ಸಂದೇಶವನ್ನು ಓದುತ್ತೇವೆ."
        "ml" -> "ചോദ്യം ചോദിക്കുക, ബഗ് അറിയിക്കുക അല്ലെങ്കിൽ നിർദ്ദേശം നൽകുക. ഞങ്ങൾ എല്ലാ സന്ദേശങ്ങളും വായിക്കുന്നു."
        "gu" -> "પ્રશ્ન પૂછો, બગ જણાવો અથવા સૂચન આપો. અમે દરેક સંદેશ વાંચીએ છીએ."
        "pa" -> "ਸਵਾਲ ਪੁੱਛੋ, ਬੱਗ ਰਿਪੋਰਟ ਕਰੋ ਜਾਂ ਸੁਝਾਅ ਦਿਓ। ਅਸੀਂ ਹਰ ਸੁਨੇਹਾ ਪੜ੍ਹਦੇ ਹਾਂ।"
        else -> "Ask a question, report a bug, or share an idea. We read every message."
    }

    fun feedbackTopicLabel(lang: String) = when (lang) {
        "hi" -> "विषय"
        "bn" -> "বিষয়"
        "mr" -> "विषय"
        "te" -> "అంశం"
        "ta" -> "தலைப்பு"
        "kn" -> "ವಿಷಯ"
        "ml" -> "വിഷയം"
        "gu" -> "વિષય"
        "pa" -> "ਵਿਸ਼ਾ"
        else -> "Topic"
    }

    fun feedbackCatBug(lang: String) = when (lang) {
        "hi" -> "बग / समस्या"
        "bn" -> "বাগ / সমস্যা"
        "mr" -> "समस्या"
        "te" -> "సమస్య"
        "ta" -> "பிழை"
        "kn" -> "ದೋಷ"
        "ml" -> "പ്രശ്നം"
        "gu" -> "સમસ્યા"
        "pa" -> "ਸਮੱਸਿਆ"
        else -> "Bug"
    }

    fun feedbackCatQuestion(lang: String) = when (lang) {
        "hi" -> "सवाल"
        "bn" -> "প্রশ্ন"
        "mr" -> "प्रश्न"
        "te" -> "ప్రశ్న"
        "ta" -> "கேள்வி"
        "kn" -> "ಪ್ರಶ್ನೆ"
        "ml" -> "ചോദ്യം"
        "gu" -> "પ્રશ્ન"
        "pa" -> "ਸਵਾਲ"
        else -> "Question"
    }

    fun feedbackCatParse(lang: String) = when (lang) {
        "hi" -> "ऑफ़र गलत पढ़ा"
        "bn" -> "অফার ভুল পড়েছে"
        "mr" -> "ऑफर चुकीची वाचली"
        "te" -> "ఆఫర్ తప్పుగా చదివింది"
        "ta" -> "சவாரி தவறாகப் படித்தது"
        "kn" -> "ಆಫರ್ ತಪ್ಪಾಗಿ ಓದಿದೆ"
        "ml" -> "ഓഫർ തെറ്റായി വായിച്ചു"
        "gu" -> "ઓફર ખોટી વંચાઈ"
        "pa" -> "ਆਫਰ ਗਲਤ ਪੜ੍ਹਿਆ"
        else -> "Offer parse"
    }

    fun feedbackCatIdea(lang: String) = when (lang) {
        "hi" -> "सुझाव"
        "bn" -> "পরামর্শ"
        "mr" -> "कल्पना"
        "te" -> "సూచన"
        "ta" -> "யோசனை"
        "kn" -> "ಸಲಹೆ"
        "ml" -> "നിർദ്ദേശം"
        "gu" -> "સૂચન"
        "pa" -> "ਸੁਝਾਅ"
        else -> "Idea"
    }

    fun feedbackInputHint(lang: String) = when (lang) {
        "hi" -> "अपना सवाल या समस्या यहाँ लिखें..."
        "bn" -> "আপনার প্রশ্ন বা সমস্যা এখানে লিখুন..."
        "mr" -> "तुमचा प्रश्न किंवा समस्या येथे लिहा..."
        "te" -> "మీ ప్రశ్న లేదా సమస్యను ఇక్కడ రాయండి..."
        "ta" -> "உங்கள் கேள்வி அல்லது சிக்கலை இங்கே எழுதுங்கள்..."
        "kn" -> "ನಿಮ್ಮ ಪ್ರಶ್ನೆ ಅಥವಾ ಸಮಸ್ಯೆಯನ್ನು ಇಲ್ಲಿ ಬರೆಯಿರಿ..."
        "ml" -> "നിങ്ങളുടെ ചോദ്യം അല്ലെങ്കിൽ പ്രശ്നം ഇവിടെ എഴുതുക..."
        "gu" -> "તમારો પ્રશ્ન કે સમસ્યા અહીં લખો..."
        "pa" -> "ਆਪਣਾ ਸਵਾਲ ਜਾਂ ਸਮੱਸਿਆ ਇੱਥੇ ਲਿਖੋ..."
        else -> "Describe your question or issue..."
    }

    fun feedbackAttachLogs(lang: String) = when (lang) {
        "hi" -> "डायग्नोस्टिक लॉग्स और सेटिंग्स साथ भेजें"
        "bn" -> "ডায়াগনস্টিক লগ ও সেটিংস সাথে পাঠান"
        "mr" -> "डायग्नोस्टिक लॉग्स आणि सेटिंग्ज जोडा"
        "te" -> "డయాగ్నస్టిక్ లాగ్స్ & సెట్టింగ్స్ జతచేయండి"
        "ta" -> "பதிவுகள் & அமைப்புகளை இணைக்கவும்"
        "kn" -> "ಲಾಗ್‌ಗಳು ಮತ್ತು ಸೆಟ್ಟಿಂಗ್‌ಗಳನ್ನು ಲಗತ್ತಿಸಿ"
        "ml" -> "ലോഗുകളും സെറ്റിംഗ്സും ഒപ്പം അയയ്ക്കുക"
        "gu" -> "લોગ્સ અને સેટિંગ્સ સાથે મોકલો"
        "pa" -> "ਲੌਗ ਅਤੇ ਸੈਟਿੰਗਾਂ ਨਾਲ ਭੇਜੋ"
        else -> "Attach diagnostic logs & settings"
    }

    fun feedbackSendBtn(lang: String) = when (lang) {
        "hi" -> "संदेश भेजें"
        "bn" -> "বার্তা পাঠান"
        "mr" -> "संदेश पाठवा"
        "te" -> "సందేశం పంపండి"
        "ta" -> "செய்தி அனுப்பு"
        "kn" -> "ಸಂದೇಶ ಕಳುಹಿಸಿ"
        "ml" -> "സന്ദേശം അയയ്ക്കുക"
        "gu" -> "સંદેશ મોકલો"
        "pa" -> "ਸੁਨੇਹਾ ਭੇਜੋ"
        else -> "Send message"
    }

    fun feedbackWhatsAppBtn(lang: String) = when (lang) {
        "hi" -> "सीधे WhatsApp पर संदेश भेजें"
        "bn" -> "সরাসরি WhatsApp-এ মেসেজ করুন"
        "mr" -> "थेट WhatsApp वर संदेश पाठवा"
        "te" -> "నేరుగా WhatsApp లో మెసేజ్ చేయండి"
        "ta" -> "நேரடியாக WhatsApp-இல் செய்தி அனுப்பவும்"
        "kn" -> "ನೇರವಾಗಿ WhatsApp ನಲ್ಲಿ ಸಂದೇಶ ಕಳುಹಿಸಿ"
        "ml" -> "നേരിട്ട് WhatsApp-ൽ സന്ദേശം അയയ്ക്കുക"
        "gu" -> "સીધા WhatsApp પર મેસેજ મોકલો"
        "pa" -> "ਸਿੱਧਾ WhatsApp ਤੇ ਸੁਨੇਹਾ ਭੇਜੋ"
        else -> "Message directly on WhatsApp"
    }

    fun feedbackSentToast(lang: String) = when (lang) {
        "hi" -> "संदेश Tafer टीम को भेज दिया गया ✓"
        "bn" -> "বার্তা Tafer টিমে পাঠানো হয়েছে ✓"
        "mr" -> "संदेश Tafer टीमला पाठवला ✓"
        "te" -> "సందేశం Tafer టీమ్‌కు పంపబడింది ✓"
        "ta" -> "செய்தி Tafer குழுவிற்கு அனுப்பப்பட்டது ✓"
        "kn" -> "ಸಂದೇಶ Tafer ತಂಡಕ್ಕೆ ಕಳುಹಿಸಲಾಗಿದೆ ✓"
        "ml" -> "സന്ദേശം Tafer ടീമിന് അയച്ചു ✓"
        "gu" -> "સંદેશ Tafer ટીમને મોકલાયો ✓"
        "pa" -> "ਸੁਨੇਹਾ Tafer ਟੀਮ ਨੂੰ ਭੇਜ ਦਿੱਤਾ ਗਿਆ ✓"
        else -> "Message sent to Tafer Team ✓"
    }

    fun feedbackOfflineToast(lang: String) = when (lang) {
        "hi" -> "ऑफ़लाइन: संदेश सेव है, इंटरनेट आते ही अपने आप चला जाएगा।"
        "bn" -> "অফলাইন: বার্তা সেভ আছে, নেট পেলেই চলে যাবে।"
        "mr" -> "ऑफलाइन: संदेश सेव्ह केला आहे, नेटवर्क आल्यावर पाठवला जाईल."
        "te" -> "ఆఫ్‌లైన్: సందేశం సేవ్ అయింది, నెట్‌వర్క్ రాగానే వెళ్తుంది."
        "ta" -> "ஆஃப்லைன்: செய்தி சேமிக்கப்பட்டது, இணையம் வந்ததும் அனுப்பப்படும்."
        "kn" -> "ಆಫ್‌ಲೈನ್: ಸಂದೇಶ ಸೇವ್ ಆಗಿದೆ, ನೆಟ್ ಬಂದಾಗ ಕಳುಹಿಸಲಾಗುತ್ತದೆ."
        "ml" -> "ഓഫ്‌ലൈൻ: സന്ദേശം സേവ് ചെയ്തു, നെറ്റ് വരുമ്പോൾ അയയ്ക്കും."
        "gu" -> "ઓફલાઇન: સંદેશ સેવ છે, નેટ આવતા જ મોકલાઈ જશે."
        "pa" -> "ਆਫਲਾਈਨ: ਸੁਨੇਹਾ ਸੇਵ ਹੈ, ਨੈੱਟ ਆਉਂਦੇ ਹੀ ਭੇਜਿਆ ਜਾਵੇਗਾ।"
        else -> "Offline: message queued and will send automatically."
    }

    fun feedbackStatusSent(lang: String) = when (lang) {
        "hi" -> "भेजा गया ✓"
        "bn" -> "পাঠানো হয়েছে ✓"
        "mr" -> "पाठवले ✓"
        "te" -> "పంపబడింది ✓"
        "ta" -> "அனுப்பப்பட்டது ✓"
        "kn" -> "ಕಳುಹಿಸಲಾಗಿದೆ ✓"
        "ml" -> "അയച്ചു ✓"
        "gu" -> "મોકલાયું ✓"
        "pa" -> "ਭੇਜਿਆ ਗਿਆ ✓"
        else -> "Sent ✓"
    }

    fun feedbackStatusQueued(lang: String) = when (lang) {
        "hi" -> "कतार में (ऑफ़लाइन)"
        "bn" -> "অপেক্ষমান (অফলাইন)"
        "mr" -> "रांगेत (ऑफलाइन)"
        "te" -> "వేచి ఉంది (ఆఫ్‌లైన్)"
        "ta" -> "காத்திருக்கிறது (ஆஃப்லைன்)"
        "kn" -> "ಕಾಯುತ್ತಿದೆ (ಆಫ್‌ಲೈನ್)"
        "ml" -> "കാത്തിരിക്കുന്നു (ഓഫ്‌ലൈൻ)"
        "gu" -> "કતારમાં (ઓફલાઇન)"
        "pa" -> "ਕਤਾਰ ਵਿੱਚ (ਆਫਲਾਈਨ)"
        else -> "Queued offline"
    }

    // --- Hidden Update screen (10 languages) ---

    fun updateTitle(lang: String) = when (lang) {
        "hi" -> "नया अपडेट उपलब्ध है"
        "bn" -> "নতুন আপডেট উপলব্ধ"
        "mr" -> "नवीन अपडेट उपलब्ध आहे"
        "te" -> "కొత్త అప్‌డేట్ అందుబాటులో ఉంది"
        "ta" -> "புதிய புதுப்பிப்பு உள்ளது"
        "kn" -> "ಹೊಸ ಅಪ್‌ಡೇಟ್ ಲಭ್ಯವಿದೆ"
        "ml" -> "പുതിയ അപ്‌ഡേറ്റ് ലഭ്യമാണ്"
        "gu" -> "નવું અપડેટ ઉપલબ્ધ છે"
        "pa" -> "ਨਵਾਂ ਅੱਪਡੇਟ ਉਪਲਬਧ ਹੈ"
        else -> "New version available"
    }

    fun updateUpToDateTitle(lang: String) = when (lang) {
        "hi" -> "ऐप अपडेटेड है ✓"
        "bn" -> "অ্যাপ আপডেটেড আছে ✓"
        "mr" -> "अ‍ॅप अपडेटेड आहे ✓"
        "te" -> "యాప్ అప్‌డేట్‌లో ఉంది ✓"
        "ta" -> "ஆப் புதுப்பிக்கப்பட்டுள்ளது ✓"
        "kn" -> "ಆ್ಯಪ್ ಅಪ್‌ಡೇಟ್ ಆಗಿದೆ ✓"
        "ml" -> "ആപ്പ് അപ്‌ഡേറ്റ് ആണ് ✓"
        "gu" -> "એપ અપડેટ છે ✓"
        "pa" -> "ਐਪ ਅੱਪਡੇਟ ਹੈ ✓"
        else -> "You're up to date ✓"
    }

    fun updateDownloadBtn(lang: String, ver: String) = when (lang) {
        "hi" -> "v$ver डाउनलोड और इंस्टॉल करें"
        "bn" -> "v$ver ডাউনলোড ও ইনস্টল করুন"
        "mr" -> "v$ver डाउनलोड आणि इन्स्टॉल करा"
        "te" -> "v$ver డౌన్‌లోడ్ & ఇన్‌స్టాల్ చేయండి"
        "ta" -> "v$ver பதிவிறக்கி நிறுவவும்"
        "kn" -> "v$ver ಡೌನ್‌ಲೋಡ್ ಮತ್ತು ಇನ್‌ಸ್ಟಾಲ್ ಮಾಡಿ"
        "ml" -> "v$ver ഡൗൺലോഡ് & ഇൻസ്റ്റാൾ ചെയ്യുക"
        "gu" -> "v$ver ડાઉનલોડ અને ઇન્સ્ટોલ કરો"
        "pa" -> "v$ver ਡਾਊਨਲੋਡ ਅਤੇ ਇੰਸਟਾਲ ਕਰੋ"
        else -> "Download & Install v$ver"
    }

    fun updateLaterBtn(lang: String) = when (lang) {
        "hi" -> "बाद में"
        "bn" -> "পরে"
        "mr" -> "नंतर"
        "te" -> "తర్వాత"
        "ta" -> "பின்னர்"
        "kn" -> "ನಂತರ"
        "ml" -> "പിന്നീട്"
        "gu" -> "પછી"
        "pa" -> "ਬਾਅਦ ਵਿੱਚ"
        else -> "Later"
    }

    fun updateOpenPageBtn(lang: String) = when (lang) {
        "hi" -> "अपडेट पेज खोलें →"
        "bn" -> "আপডেট পেজ খুলুন →"
        "mr" -> "अपडेट पेज उघडा →"
        "te" -> "అప్‌డేట్ పేజీ తెరవండి →"
        "ta" -> "புதுப்பிப்பு பக்கத்தைத் திற →"
        "kn" -> "ಅಪ್‌ಡೇಟ್ ಪುಟ ತೆರೆಯಿರಿ →"
        "ml" -> "അപ്‌ഡേറ്റ് പേജ് തുറക്കുക →"
        "gu" -> "અપડેટ પેજ ખોલો →"
        "pa" -> "ਅੱਪਡੇਟ ਪੇਜ ਖੋਲ੍ਹੋ →"
        else -> "Open update page →"
    }

    fun spokenAdvice(lang: String, verdict: DecisionVerdict, netProfit: Double, netPerKm: Double, fallback: String): String {
        val net = netProfit.roundToInt()
        val perKm = netPerKm.roundToInt()
        return when (lang) {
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
            "hi" -> "Tafer राइड कैसे चुनता है"
            "bn" -> "Tafer কীভাবে রাইড বাছে"
            "mr" -> "Tafer राईड कशी निवडतो"
            "te" -> "Tafer రైడ్‌లను ఎలా ఎంచుకుంటుంది"
            "ta" -> "Tafer சவாரிகளை எவ்வாறு தேர்கிறது"
            "kn" -> "Tafer ರೈಡ್‌ಗಳನ್ನು ಹೇಗೆ ಆಯ್ಕೆ ಮಾಡುತ್ತದೆ"
            "ml" -> "Tafer റൈഡുകൾ എങ്ങനെ തിരഞ്ഞെടുക്കുന്നു"
            "gu" -> "Tafer રાઇડ કેવી રીતે પસંદ કરે છે"
            "pa" -> "Tafer ਰਾਈਡ ਕਿਵੇਂ ਚੁਣਦਾ ਹੈ"
            else -> "How Tafer Picks Rides"
        }
        4 -> when (lang) {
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
            "hi" -> "हम आपके वाहन का ईंधन/EV खर्च और कमीशन अपने आप भर देंगे।"
            "bn" -> "আমরা আপনার গাড়ির জ্বালানি/EV খরচ ও কমিশন স্বয়ংক্রিয়ভাবে সেট করে দেব।"
            "mr" -> "आम्ही तुमच्या वाहनाचा इंधन/EV खर्च आणि कमिशन आपोआप सेट करू."
            "te" -> "మీ వాహనం ఇంధనం/EV ఖర్చు మరియు కమిషన్ మేము ఆటోమేటిక్‌గా సెట్ చేస్తాము."
            "ta" -> "உங்கள் வாகனத்தின் எரிபொருள்/EV செலவு மற்றும் கமிஷனை தானாக அமைப்போம்."
            "kn" -> "ನಿಮ್ಮ ವಾಹನದ ಇಂಧನ/EV ವೆಚ್ಚ ಮತ್ತು ಕಮಿಷನ್ ಸ್ವಯಂಚಾಲಿತವಾಗಿ ಹೊಂದಿಸುತ್ತೇವೆ."
            "ml" -> "നിങ്ങളുടെ വാഹനത്തിന്റെ ഇന്ധനം/EV ചെലവും കമ്മീഷനും ഓട്ടോമാറ്റിക്കായി സെറ്റ് ചെയ്യും."
            "gu" -> "અમે તમારા વાહનનો ઇંધણ/EV ખર્ચ અને કમિશન આપમેળે સેટ કરી દઈશું."
            "pa" -> "ਅਸੀਂ ਤੁਹਾਡੇ ਵਾਹਨ ਦਾ ਤੇਲ/EV ਖਰਚ ਅਤੇ ਕਮਿਸ਼ਨ ਆਪਣੇ ਆਪ ਸੈੱਟ ਕਰ ਦੇਵਾਂਗੇ।"
            else -> "Set your mileage, fuel price, and whether you own or rent your vehicle."
        }
        3 -> when (lang) {
            "hi" -> "हर ऑफ़र को आपके असली मुनाफ़े और Google Maps रूट पर परखा जाता है।"
            "bn" -> "প্রতিটি অফার আপনার আসল লাভ ও Google Maps রুট অনুযায়ী যাচাই করা হয়।"
            "mr" -> "प्रत्येक ऑफर तुमच्या खऱ्या नफ्यानुसार आणि Google Maps रूटनुसार तपासली जाते."
            "te" -> "ప్రతి ఆఫర్ మీ నిజమైన లాభం మరియు Google Maps రూట్ ప్రకారం తనిఖీ చేయబడుతుంది."
            "ta" -> "ஒவ்வொரு சவாரியும் உங்கள் நிகர லாபம் மற்றும் Google Maps வழியின்படி சரிபார்க்கப்படும்."
            "kn" -> "ಪ್ರತಿ ಆಫರ್ ಅನ್ನು ನಿಮ್ಮ ನಿಜವಾದ ಲಾಭ ಮತ್ತು Google Maps ಮಾರ್ಗದ ಪ್ರಕಾರ ಪರಿಶೀಲಿಸಲಾಗುತ್ತದೆ."
            "ml" -> "ഓരോ ഓഫറും നിങ്ങളുടെ യഥാർത്ഥ ലാഭവും Google Maps റൂട്ടും അടിസ്ഥാനമാക്കി പരിശോധിക്കും."
            "gu" -> "દરેક ઓફર તમારા અસલી નફા અને Google Maps રૂટ મુજબ તપાસાય છે."
            "pa" -> "ਹਰ ਆਫਰ ਤੁਹਾਡੇ ਅਸਲੀ ਮੁਨਾਫ਼ੇ ਅਤੇ Google Maps ਰੂਟ ਮੁਤਾਬਕ ਪਰਖਿਆ ਜਾਂਦਾ ਹੈ।"
            else -> "Every incoming offer is checked against your real net profit and Google Maps route."
        }
        4 -> when (lang) {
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
                "hi" -> "आगे: राइड के नियम देखें →"
                "bn" -> "পরবর্তী: রাইডের নিয়ম দেখুন →"
                "mr" -> "पुढे: राईडचे नियम पहा →"
                "te" -> "తర్వాత: రైడ్ నియమాలు →"
                "ta" -> "அடுத்து: சவாரி விதிகள் →"
                "kn" -> "ಮುಂದೆ: ರೈಡ್ ನಿಯಮಗಳು →"
                "ml" -> "അടുത്തത്: റൈഡ് നിയമങ്ങൾ →"
                "gu" -> "આગળ: રાઇડના નિયમો →"
                "pa" -> "ਅੱਗੇ: ਰਾਈਡ ਦੇ ਨਿਯਮ →"
                else -> "Next: Ride Accept Rules →"
            }
        }
        3 -> when (lang) {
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
        4 -> if (isEditMode) {
            when (lang) {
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
