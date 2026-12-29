// Everything the page says. Every text is [Arabic, English]; {lang} in a picture's path becomes ar or en.
// tools/release.js writes the version here.
window.APP = {
  name: ["أوّاب", "Awwab"],
  repo: "Sattout-Flix/Flix-Desk-Mobile",
  file: "Flix-Desk.apk",
  version: "0.12.1",
  title: ["أوّاب لأندرويد · الأذان ومواقيت الصلاة والقرآن بلا إعلانات", "Awwab for Android · adhan, prayer times and Quran without ads"],
  tagline: ["الأذان والقرآن والأذكار، بلا إعلانات", "Adhan, Quran and adhkar, without ads"],
  intro: [
    "مجاني ومفتوح المصدر، وبلا حساب. المواقيت والقرآن والأذكار تعمل بلا إنترنت. ومعها، إن أحببت، نوتشي حول الكاميرا ومشمش على شاشتك.",
    "Free, open source, no account. Prayer times, Quran and adhkar work without internet. And if you like: Notchi around the camera, and Mishmish on your screen."
  ],
  needs: ["أندرويد 12 وأحدث · نحو 11 ميغابايت", "Android 12 or newer · about 11 MB"],

  skies: {
    label: ["سماء الصفحة", "The sky of this page"],
    said: ["هكذا تتغيّر السماء في التطبيق", "This is how the sky changes in the app"],
    names: { fajr: ["الفجر", "Fajr"], sunrise: ["الشروق", "Sunrise"], dhuhr: ["الظهر", "Dhuhr"], asr: ["العصر", "Asr"], maghrib: ["المغرب", "Maghrib"], isha: ["العشاء", "Isha"] },
    shot: "shots/{lang}/home-{sky}.webp",
    alt: ["الصفحة الأولى في أوّاب: الصلاة القادمة ومواقيت اليوم", "The first page of Awwab: the next prayer and today's times"]
  },

  notchi: {
    open: ["افتح نوتشي", "Open Notchi"], close: ["أغلق نوتشي", "Close Notchi"], again: ["جرّب نوتشي", "Try Notchi"],
    said: ["تجربة على الصفحة. في التطبيق 13 صفحة.", "A demo on this page. The app has 13 pages."],
    pages: { prayer: ["الصلاة", "Prayer"], dhikr: ["الأذكار", "Adhkar"], timer: ["التركيز", "Focus"], water: ["الماء", "Water"] },
    prayer: ["في التطبيق: الوقت والعدّ التنازلي", "In the app: its time and a countdown"],
    dhikr: ["سُبْحَانَ الله", "سُبْحَانَ الله"], count: ["المس للعدّ", "Touch to count"],
    focus: ["دقيقة تركيز، ثم راحة", "minutes of focus, then a break"], start: ["ابدأ", "Start"], pause: ["توقّف", "Pause"], go: ["تابع", "Go on"],
    of: ["من 2000 مل", "of 2000 ml"], drink: ["شربت 250", "+ 250"], less: ["أنقص 250", "250 less"]
  },

  facts: {
    title: ["باختصار", "At a glance"],
    tiles: [
      ["20", ["طريقة لحساب المواقيت", "ways to work out prayer times"], ["قارنها بمسجدك.", "Compare them with your mosque."]],
      ["4", ["أصوات أذان", "adhan voices"], ["أو ملف صوت من هاتفك.", "Or a sound file of your own."]],
      ["0", ["إعلانات، ولا حساب", "ads, and no account"], ["ولا يُجمع عنك شيء.", "Nothing about you is collected."]],
      ["13", ["صفحة في نوتشي", "pages in Notchi"], ["رتّبها كما تريد، وأخفِ ما لا يلزمك.", "Put them in your order and hide what you don't need."], [
        ["موسيقى", "Music"], ["أذكار", "Adhkar"], ["الصلاة القادمة", "Next prayer"], ["الطقس", "Weather"], ["مؤقّت تركيز", "Focus timer"], ["مهام", "Tasks"], ["ماء", "Water"],
        ["تذكيرات", "Reminders"], ["تقويم", "Calendar"], ["تحكّم", "Controls"], ["رفّ", "Shelf"], ["البطارية", "Battery"], ["الإشعارات", "Notifications"]]]
    ]
  },

  tour: {
    title: ["جولة في التطبيق", "A look inside"],
    items: [
      ["adhan", ["الأذان", "Adhan"], ["يأتي في وقته والهاتف نائم. لكل صلاة صوتها وقوّتها، أو إشعار فقط.", "It comes on time while the phone sleeps. Each prayer has its own voice and loudness, or just a notification."]],
      ["sources", ["المواقيت", "Prayer times"], ["تُحسب على هاتفك بعشرين طريقة، أو من جدول مسجدك.", "Worked out on your phone in 20 methods, or from your mosque's timetable."]],
      ["read", ["القرآن", "Quran"], ["بصفحات مصحف المدينة، مع التفسير الميسر والبحث. ومكانك محفوظ.", "By the pages of the Medina mushaf, with tafsir and search. Your place is kept."]],
      ["adhkar", ["الأذكار", "Adhkar"], ["أذكار الصباح والمساء بعدّاد وتذكير.", "Morning and evening, with a counter and a reminder."]],
      ["qibla", ["القبلة", "Qibla"], ["أدر هاتفك حتى يستقيم السهم.", "Turn the phone until the needle is straight."]],
      ["widgets", ["الويدجت", "Widgets"], ["خمس على شاشتك، لكل واحدة شكلها ولونها.", "Five for your screen, each with its own style and colour."]],
      ["notch", ["نوتشي", "Notchi"], ["المس تحت الكاميرا فيكبر، فوق أي تطبيق. ورتّب صفحاته كما تريد.", "Touch below the camera and it grows, over any app. Put its pages in your order."]]
    ]
  },

  mishmish: {
    title: ["تعرّف على مشمش", "Meet Mishmish"],
    said: ["رفيق صغير ذو فرو. ألبسه كما تحب، أو أوقفه متى شئت.", "A small furry companion. Dress him as you like, or switch him off."],
    alt: ["مشمش باثني عشر طقمًا", "Mishmish in twelve of his outfits"],
    wave: ["مشمش يلوّح لك", "Mishmish waves at you"],
    cards: [
      ["eat", ["اعتنِ به", "Look after him"], ["أطعمه وحمّمه والعب معه.", "Feed him, bathe him, play with him."]],
      ["dream", ["لا يزعجك", "He keeps out of the way"], ["يختفي في الألعاب وفي ملء الشاشة وحين تكتب.", "He hides in games, in full screen and while you type."]],
      ["old", ["يكبر معك", "He grows old"], ["بعد أسبوعين يمشي بعكّاز. ولا يمرض، ويمكنك أن تبدأ عمره من جديد.", "After two weeks he walks with a cane. He is never ill, and you can start his life again."]]
    ]
  },

  install: {
    title: ["التثبيت", "Install"],
    steps: [
      [["نزّل الملف", "Download the file"], ["اسمه Flix-Desk.apk، وهو الاسم الأقدم. بعد التثبيت ترى أوّاب.", "It is called Flix-Desk.apk, the older name. Once installed you see Awwab."]],
      [["افتحه واسمح بالتثبيت", "Open it and allow the install"], ["يسألك أندرويد عن هذا المصدر.", "Android asks about this source."]],
      [["اختر مدينتك", "Choose your city"], ["والباقي متى شئت.", "The rest can wait."]]
    ],
    samsung: ["على سامسونج إن منعك: الإعدادات ← الأمان والخصوصية ← أداة الحظر التلقائي. أوقفها، ثم شغّلها من جديد بعد التثبيت.",
      "If a Samsung phone blocks it: Settings → Security and privacy → Auto Blocker. Switch it off, then on again after installing."],
    scan: ["امسح الرمز بكاميرا هاتفك", "Scan it with your phone's camera"]
  },

  check: {
    title: ["تحقّق بنفسك", "Check for yourself"],
    ask: ["ليس من متجر. ما الذي يمكنك التحقق منه؟", "Not from a store. What can you check?"],
    items: [
      ["صنعه شخص واحد، ولم يفحصه متجر. لكن الكود كله منشور على GitHub.", "One person made it and no store has reviewed it. But all the code is public on GitHub."],
      ["بصمة الملف (SHA-256) مكتوبة مع كل إصدار، لتقارنها إن أردت.", "The file's fingerprint (SHA-256) is written with each release, so you can compare it."],
      ["لا يطلب الكاميرا ولا الميكروفون ولا جهات الاتصال.", "It never asks for the camera, the microphone or your contacts."],
      ["إن عرض Play Protect فحص الملف فاقبل. وبعد التثبيت أوقف إذن المتصفح بتثبيت التطبيقات.", "If Play Protect offers to scan the file, accept. After installing, take back the browser's permission to install apps."]
    ],
    code: ["الكود على GitHub", "Source on GitHub"], release: ["الإصدار وبصمته", "The release and its fingerprint"]
  },

  privacy: {
    title: ["الخصوصية", "Privacy"],
    said: ["مدينتك وملاحظاتك ومهامك وإشعاراتك تبقى على هاتفك. ويتصل التطبيق بثلاثة عناوين فقط:", "Your city, notes, tasks and notifications stay on your phone. The app contacts only three addresses:"],
    items: [
      ["github.com", ["النسخ الجديدة، إلى أن توقفها.", "New versions, until you switch that off."]],
      ["api.open-meteo.com", ["الطقس، إن شغّلته. يُرسل مكان مدينتك بالتقريب.", "Weather, if you switch it on. Sends your city's rough position."]],
      ["api.aladhan.com", ["المواقيت من الإنترنت، إن اخترتها. يُرسل مكان مدينتك بالتقريب وطريقة الحساب.", "Online prayer times, if you choose them. Sends your city's rough position and the method."]]
    ],
    last: ["لا يُطلب إذن إلا حين يحتاجه قسم، ولا توجد خدمة وصول.", "A permission is asked for only when a part needs it. There is no accessibility service."],
    page: ["وهذه الصفحة على GitHub، بلا كوكيز ولا أدوات تتبّع.", "This page is hosted on GitHub, with no cookies and no trackers."]
  },

  honest: {
    title: ["قبل أن تثبّته", "Before you install it"],
    items: [
      ["المواقيت حساب، وقد تختلف عن مسجدك بدقائق. قارنها أول يوم.", "Prayer times are calculated and can differ from your mosque by minutes. Compare them on the first day."],
      ["صُنع لهاتفي Galaxy S26 Ultra و S24 Ultra. على غيرهما قد تحتاج إلى ضبط مكان نوتشي وحجمه.", "Made for a Galaxy S26 Ultra and S24 Ultra. On other phones you may need to adjust Notchi's place and size."],
      ["لأندرويد فقط، ولا نسخة منه لآيفون.", "For Android only. There is no iPhone version."],
      ["الصور هنا من هاتف افتراضي.", "The pictures here come from a virtual phone."]
    ]
  },

  faq: {
    title: ["أسئلة", "Questions"],
    items: [
      [["ماذا أفعل ليصل الأذان في وقته؟", "How do I make sure the adhan comes on time?"], ["اجعل بطارية التطبيق «غير مقيّد»، فسامسونج توقف التطبيقات لتوفير البطارية. وارفع صوت المنبّه، فالأذان يتبعه.", "Set the app's battery use to Unrestricted, because Samsung puts apps to sleep. And turn up the alarm volume, which the adhan follows."]],
      [["ما معنى أوّاب؟", "What does Awwab mean?"], ["كثير الرجوع إلى الله. سورة ص، الآية 30:", "One who keeps turning back to God. Quran 38:30:"], "نِعْمَ ٱلْعَبْدُ ۖ إِنَّهُۥٓ أَوَّابٌ"],
      [["هل يستهلك البطارية؟", "Does it use much battery?"], ["قليلًا. يتوقف مشمش ونوتشي حين تنطفئ الشاشة. وفي تجربة على S26 Ultra أخذا معًا نحو 3% من نواة واحدة من المعالج والشاشة تعمل.", "A little. Mishmish and Notchi stop when the screen is off. In a test on an S26 Ultra they took about 3% of one processor core together, with the screen on."]],
      [["هل أحتاج إلى الإنترنت؟", "Do I need the internet?"], ["لا للمواقيت المحسوبة على الهاتف والقرآن والأذكار. نعم للطقس والنسخ الجديدة.", "Not for times worked out on the phone, the Quran or the adhkar. Yes for the weather and new versions."]],
      [["هل أستطيع إيقاف مشمش أو نوتشي؟", "Can I switch Mishmish or Notchi off?"], ["نعم، لكل منهما مفتاح، والباقي يعمل بدونهما.", "Yes, each has its own switch, and the rest works without them."]],
      [["كيف تصلني النسخ الجديدة؟", "How do new versions reach me?"], ["يخبرك التطبيق بها. ولا يُنزَّل شيء قبل أن تضغط الزر.", "The app tells you. Nothing is downloaded before you press the button."]]
    ]
  },

  words: {
    tour: ["الجولة", "Tour"], install: ["التثبيت", "Install"], faq: ["أسئلة", "Questions"], download: ["نزّل لأندرويد", "Download for Android"], phone: ["افتحها على هاتفك", "Open it on your phone"],
    see: ["شاهد التطبيق", "See the app"], version: ["النسخة", "Version"], theme: ["داكن أو فاتح", "Dark or light"], lang: ["English", "العربية"], get: ["نزّل أوّاب", "Download Awwab"],
    send: ["أرسله لمن قد ينفعه", "Send it to someone it may help"], sent: ["أوّاب: الأذان والقرآن والأذكار لأندرويد، مجاني وبلا إعلانات.", "Awwab: adhan, Quran and adhkar for Android, free and without ads."], copied: ["نُسخ الرابط", "Link copied"],
    issue: ["مشكلة أو فكرة؟", "A problem or an idea?"], also: ["RestAura لويندوز", "RestAura for Windows"], ties: ["لا علاقة لأوّاب بسامسونج أو غوغل.", "Awwab is not connected with Samsung or Google."]
  }
};
