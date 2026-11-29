# Store-listing texts for Google Play, one entry per Play Console language.
# Run:  python3 store/listings/listings.py   → writes <lang>.txt files and checks Play's length limits
# (title ≤ 30, short description ≤ 80, full description ≤ 4000 characters).

L = {}

L["en-US"] = dict(
title="XCosmo: Satellite Tracker",
short="Every satellite & debris live: passes over you, collision alerts, launches.",
full="""XCosmo tracks everything orbiting the Earth — live, on a holographic 3-D globe.

🛰 EVERY OBJECT, LIVE
Thousands of satellites, the ISS and Tiangong, rocket bodies and debris clouds, computed on your phone with the standard SGP4 model from official orbit data (CelesTrak). Filter LEO · MEO · GEO · HEO, satellites · debris · rocket bodies, or families like ISRO, Starlink, OneWeb, navigation and weather. Tap any object to see its orbit, ground track and coverage.

⏱ WHAT PASSED OVER YOU — AND WHAT WILL
Pick any place (GPS, a city or coordinates) and any time: every pass within ±1, 6, 12 or 24 hours or the next 3 days, with rise/set direction, highest elevation, duration and naked-eye visibility. Live countdown, sky plot, add-to-calendar and a ±12 h time machine on the globe.

🔎 SEARCH + PAYLOAD & MISSION
Type "Starlink", "Cartosat" or a NORAD number. Each object shows live position, orbit elements, TLE (copy with one tap), owner and launch facts — and what it carries: payload, instruments, operator, manufacturer and mission (Wikipedia/Wikidata, in your language where available).

🧮 ORBIT FROM A STATE VECTOR (HPOP)
Enter position & velocity or orbital elements at an epoch (J2000, TEME or ECEF). A high-precision numerical propagator (EGM96 gravity up to 70×70, Sun & Moon, drag, solar radiation pressure) computes the orbit, re-entry, passes over you, and draws it on the globe.

📡 GROUND-STATION SCHEDULES
AOS/LOS schedules over ISTRAC/ISRO stations (Bengaluru, Lucknow, Port Blair, Mauritius, Brunei, Biak …), worldwide stations, or your own.

🛡 COLLISION WATCH
Pin satellites and XCosmo checks them against the whole public catalogue (CelesTrak SOCRATES): close approaches, miss distance, probability — plus alerts for orbit changes and re-entries.

🚀 LAUNCHES · ☄️ SKY · 🌞 SPACE WEATHER
Every launch worldwide with countdowns and alerts; meteor showers, eclipses, asteroids passing Earth, comets, fireballs, Kp index and solar flares.

📊 EXPORT ANYTHING
Save or share passes, schedules, orbit data, ephemerides, launches and more as Excel (.xlsx) or CSV — or a screenshot of the globe.

👁 SKY VIEW · 🌐 10 LANGUAGES · 🔗 SOURCES ON EVERY NUMBER
Point your phone at the sky to find satellites. English, हिन्दी, Español, Français, Deutsch, Português, Русский, العربية, 中文, 日本語. Every value links to its source.

Free for 10 days with everything. After that the live globe, ISS, launches and sky events stay free; unlock the rest once — no subscription, no ads, no account.

Not for operational or safety-critical use.""",
notes="New: export to Excel/CSV/screenshot, payload & mission info, HPOP orbit from a state vector, add passes and launches to your calendar, faster search.",
)

L["hi-IN"] = dict(
title="XCosmo: सैटेलाइट ट्रैकर",
short="हर उपग्रह व मलबा लाइव: आपके ऊपर से पास, टक्कर अलर्ट, प्रक्षेपण।",
full="""XCosmo पृथ्वी की परिक्रमा करने वाली हर वस्तु को लाइव ट्रैक करता है — एक होलोग्राफ़िक 3-D ग्लोब पर।

🛰 हर वस्तु, लाइव
हज़ारों उपग्रह, ISS और तियांगोंग, रॉकेट बॉडी और मलबा — आधिकारिक कक्षा डेटा (CelesTrak) से मानक SGP4 मॉडल द्वारा आपके फ़ोन पर गणना। LEO · MEO · GEO · HEO, उपग्रह · मलबा · रॉकेट बॉडी या ISRO, Starlink, OneWeb, नेविगेशन, मौसम जैसे परिवारों से फ़िल्टर करें। किसी भी वस्तु पर टैप कर उसकी कक्षा, ज़मीनी पथ और कवरेज देखें।

⏱ आपके ऊपर से क्या गुज़रा — और क्या गुज़रेगा
कोई भी स्थान (GPS, शहर या निर्देशांक) और कोई भी समय चुनें: ±1, 6, 12, 24 घंटे या अगले 3 दिनों के हर पास — उदय/अस्त दिशा, अधिकतम ऊँचाई, अवधि और नंगी आँखों से दृश्यता। लाइव काउंटडाउन, स्काई प्लॉट, कैलेंडर में जोड़ें और ग्लोब पर ±12 घंटे की टाइम मशीन।

🔎 खोज + पेलोड और मिशन
"Starlink", "Cartosat" या NORAD संख्या लिखें। हर वस्तु की लाइव स्थिति, कक्षीय तत्व, TLE (एक टैप में कॉपी), स्वामी, प्रक्षेपण विवरण — और वह क्या ले जा रही है: पेलोड, उपकरण, संचालक, निर्माता और मिशन (Wikipedia/Wikidata, जहाँ उपलब्ध हो आपकी भाषा में)।

🧮 स्टेट वेक्टर से कक्षा (HPOP)
किसी युग पर स्थिति व वेग या कक्षीय तत्व दें (J2000, TEME या ECEF)। उच्च-परिशुद्धता संख्यात्मक प्रोपेगेटर (EGM96 गुरुत्व 70×70 तक, सूर्य-चंद्र, वायुमंडलीय कर्षण, सौर विकिरण दाब) कक्षा, पुनःप्रवेश और आपके ऊपर के पास निकालकर ग्लोब पर दिखाता है।

📡 ग्राउंड-स्टेशन शेड्यूल
ISTRAC/ISRO स्टेशनों (बेंगलुरु, लखनऊ, पोर्ट ब्लेयर, मॉरीशस, ब्रुनेई, बियाक …), विश्व के स्टेशनों या अपने स्टेशन पर AOS/LOS शेड्यूल।

🛡 टक्कर निगरानी
उपग्रह पिन करें — XCosmo उन्हें पूरे सार्वजनिक कैटलॉग (CelesTrak SOCRATES) से जाँचता है: निकट पहुँच, दूरी, संभावना — साथ में कक्षा परिवर्तन व पुनःप्रवेश अलर्ट।

🚀 प्रक्षेपण · ☄️ आकाश · 🌞 अंतरिक्ष मौसम
दुनिया भर के प्रक्षेपण काउंटडाउन व अलर्ट के साथ; उल्का वर्षा, ग्रहण, पृथ्वी के पास से गुज़रते क्षुद्रग्रह, धूमकेतु, फ़ायरबॉल, Kp सूचकांक और सौर ज्वालाएँ।

📊 कुछ भी निर्यात करें
पास, शेड्यूल, कक्षा डेटा, एफ़ेमेरिस, प्रक्षेपण आदि को Excel (.xlsx) या CSV में सहेजें/साझा करें — या ग्लोब का स्क्रीनशॉट।

👁 स्काई व्यू · 🌐 10 भाषाएँ · 🔗 हर संख्या का स्रोत
फ़ोन को आकाश की ओर करके उपग्रह खोजें। हर मान अपने स्रोत से जुड़ा है।

10 दिन सब कुछ मुफ़्त। उसके बाद लाइव ग्लोब, ISS, प्रक्षेपण और आकाशीय घटनाएँ मुफ़्त रहती हैं; बाकी एक बार में अनलॉक करें — कोई सदस्यता, विज्ञापन या खाता नहीं।

परिचालन या सुरक्षा-महत्वपूर्ण उपयोग के लिए नहीं।""",
notes="नया: Excel/CSV/स्क्रीनशॉट निर्यात, पेलोड व मिशन जानकारी, स्टेट वेक्टर से HPOP कक्षा, पास और प्रक्षेपण कैलेंडर में जोड़ें, तेज़ खोज।",
)

L["es-ES"] = dict(
title="XCosmo: rastreador satélites",
short="Todos los satélites y la basura espacial en vivo: pasos, alertas y lanzamientos.",
full="""XCosmo sigue en vivo todo lo que orbita la Tierra, sobre un globo holográfico en 3D.

🛰 CADA OBJETO, EN VIVO
Miles de satélites, la ISS y Tiangong, cuerpos de cohete y nubes de basura, calculados en tu teléfono con el modelo estándar SGP4 a partir de datos orbitales oficiales (CelesTrak). Filtra LEO · MEO · GEO · HEO, satélites · basura · cohetes, o familias como ISRO, Starlink, OneWeb, navegación y meteorología. Toca un objeto para ver su órbita, traza y cobertura.

⏱ LO QUE PASÓ SOBRE TI — Y LO QUE PASARÁ
Elige cualquier lugar (GPS, ciudad o coordenadas) y momento: todos los pasos en ±1, 6, 12 o 24 h o los próximos 3 días, con dirección, elevación máxima, duración y visibilidad a simple vista. Cuenta atrás, gráfico del cielo, añadir al calendario y máquina del tiempo de ±12 h.

🔎 BÚSQUEDA + CARGA ÚTIL Y MISIÓN
Escribe "Starlink", "Cartosat" o un número NORAD. Cada objeto muestra posición en vivo, elementos orbitales, TLE (copia con un toque), propietario, lanzamiento y lo que lleva: carga útil, instrumentos, operador, fabricante y misión (Wikipedia/Wikidata, en tu idioma si existe).

🧮 ÓRBITA DESDE UN VECTOR DE ESTADO (HPOP)
Introduce posición y velocidad o elementos orbitales en una época (J2000, TEME o ECEF). Un propagador numérico de alta precisión (gravedad EGM96 hasta 70×70, Sol y Luna, resistencia, presión de radiación) calcula la órbita, la reentrada y los pasos, y la dibuja en el globo.

📡 ESTACIONES TERRENAS · 🛡 VIGILANCIA DE COLISIONES
Horarios AOS/LOS sobre estaciones de ISRO, del mundo o propias. Fija satélites y XCosmo los compara con todo el catálogo público (CelesTrak SOCRATES): aproximaciones, distancia y probabilidad, más alertas de maniobras y reentradas.

🚀 LANZAMIENTOS · ☄️ CIELO · 🌞 CLIMA ESPACIAL
Todos los lanzamientos con cuenta atrás y alertas; lluvias de meteoros, eclipses, asteroides cercanos, cometas, bólidos, índice Kp y fulguraciones.

📊 EXPORTA LO QUE QUIERAS
Guarda o comparte pasos, horarios, datos orbitales, efemérides y lanzamientos en Excel (.xlsx) o CSV, o una captura del globo.

👁 VISTA DEL CIELO · 🌐 10 IDIOMAS · 🔗 FUENTES EN CADA DATO

Gratis 10 días con todo. Después el globo, la ISS, los lanzamientos y los eventos del cielo siguen gratis; desbloquea el resto una vez: sin suscripción, anuncios ni cuenta.

No apto para uso operativo o crítico para la seguridad.""",
notes="Novedades: exportar a Excel/CSV/captura, información de carga útil y misión, órbita HPOP desde vector de estado, pasos y lanzamientos al calendario, búsqueda más rápida.",
)

L["fr-FR"] = dict(
title="XCosmo : suivi de satellites",
short="Satellites et débris en direct : passages, alertes de collision, lancements.",
full="""XCosmo suit en direct tout ce qui orbite autour de la Terre, sur un globe holographique en 3D.

🛰 CHAQUE OBJET, EN DIRECT
Des milliers de satellites, l’ISS et Tiangong, étages de fusée et nuages de débris, calculés sur votre téléphone avec le modèle standard SGP4 à partir des données orbitales officielles (CelesTrak). Filtrez LEO · MEO · GEO · HEO, satellites · débris · étages, ou des familles comme ISRO, Starlink, OneWeb, navigation et météo. Touchez un objet pour voir orbite, trace au sol et couverture.

⏱ CE QUI EST PASSÉ AU-DESSUS DE VOUS — ET CE QUI PASSERA
Choisissez un lieu (GPS, ville ou coordonnées) et une heure : tous les passages sur ±1, 6, 12 ou 24 h ou les 3 prochains jours, avec direction, élévation maximale, durée et visibilité à l’œil nu. Compte à rebours, carte du ciel, ajout au calendrier et machine à remonter le temps ±12 h.

🔎 RECHERCHE + CHARGE UTILE ET MISSION
Tapez « Starlink », « Cartosat » ou un numéro NORAD. Position en direct, éléments orbitaux, TLE (copie en un geste), propriétaire, lancement — et ce que l’objet emporte : charge utile, instruments, opérateur, constructeur et mission (Wikipédia/Wikidata, dans votre langue si possible).

🧮 ORBITE À PARTIR D’UN VECTEUR D’ÉTAT (HPOP)
Saisissez position et vitesse ou éléments orbitaux à une époque (J2000, TEME ou ECEF). Un propagateur numérique de haute précision (gravité EGM96 jusqu’à 70×70, Soleil et Lune, traînée, pression de radiation) calcule l’orbite, la rentrée et les passages, et la trace sur le globe.

📡 STATIONS SOL · 🛡 SURVEILLANCE DES COLLISIONS
Horaires AOS/LOS sur les stations de l’ISRO, du monde ou les vôtres. Épinglez des satellites : XCosmo les compare à tout le catalogue public (CelesTrak SOCRATES) — rapprochements, distance, probabilité, alertes de manœuvre et de rentrée.

🚀 LANCEMENTS · ☄️ CIEL · 🌞 MÉTÉO SPATIALE
Tous les lancements avec compte à rebours et alertes ; étoiles filantes, éclipses, astéroïdes proches, comètes, bolides, indice Kp et éruptions solaires.

📊 EXPORTEZ TOUT
Enregistrez ou partagez passages, horaires, données orbitales, éphémérides et lancements en Excel (.xlsx) ou CSV, ou une capture du globe.

👁 VUE DU CIEL · 🌐 10 LANGUES · 🔗 SOURCE POUR CHAQUE VALEUR

Gratuit 10 jours avec tout. Ensuite le globe, l’ISS, les lancements et les événements du ciel restent gratuits ; débloquez le reste une fois — sans abonnement, publicité ni compte.

Non destiné à un usage opérationnel ou critique pour la sécurité.""",
notes="Nouveau : export Excel/CSV/capture, informations sur la charge utile, orbite HPOP depuis un vecteur d’état, passages et lancements dans l’agenda, recherche plus rapide.",
)

L["de-DE"] = dict(
title="XCosmo: Satelliten-Tracker",
short="Alle Satelliten & Trümmer live: Überflüge, Kollisionswarnungen, Starts.",
full="""XCosmo verfolgt alles, was die Erde umkreist — live auf einem holografischen 3D-Globus.

🛰 JEDES OBJEKT, LIVE
Tausende Satelliten, ISS und Tiangong, Raketenstufen und Trümmerwolken, auf dem Handy mit dem Standardmodell SGP4 aus offiziellen Bahndaten (CelesTrak) berechnet. Filter nach LEO · MEO · GEO · HEO, Satelliten · Trümmer · Raketenstufen oder Familien wie ISRO, Starlink, OneWeb, Navigation und Wetter. Antippen zeigt Bahn, Bodenspur und Abdeckung.

⏱ WAS ÜBER DICH FLOG — UND FLIEGEN WIRD
Beliebiger Ort (GPS, Stadt oder Koordinaten) und Zeitpunkt: alle Überflüge in ±1, 6, 12 oder 24 h oder den nächsten 3 Tagen mit Richtung, maximaler Höhe, Dauer und Sichtbarkeit mit bloßem Auge. Countdown, Himmelskarte, Kalendereintrag und ±12-h-Zeitmaschine.

🔎 SUCHE + NUTZLAST & MISSION
„Starlink“, „Cartosat“ oder eine NORAD-Nummer eingeben. Live-Position, Bahnelemente, TLE (mit einem Tipp kopieren), Eigentümer, Start — und was an Bord ist: Nutzlast, Instrumente, Betreiber, Hersteller und Mission (Wikipedia/Wikidata, wenn möglich in deiner Sprache).

🧮 BAHN AUS ZUSTANDSVEKTOR (HPOP)
Position und Geschwindigkeit oder Bahnelemente zu einer Epoche eingeben (J2000, TEME oder ECEF). Ein hochgenauer numerischer Propagator (EGM96 bis 70×70, Sonne & Mond, Luftwiderstand, Strahlungsdruck) berechnet Bahn, Wiedereintritt und Überflüge und zeigt sie auf dem Globus.

📡 BODENSTATIONEN · 🛡 KOLLISIONSWACHE
AOS/LOS-Pläne für ISRO-, weltweite oder eigene Stationen. Angepinnte Satelliten werden gegen den gesamten öffentlichen Katalog geprüft (CelesTrak SOCRATES): Annäherungen, Abstand, Wahrscheinlichkeit, dazu Warnungen bei Bahnänderungen und Wiedereintritt.

🚀 STARTS · ☄️ HIMMEL · 🌞 WELTRAUMWETTER
Alle Starts mit Countdown und Erinnerung; Meteorströme, Finsternisse, nahe Asteroiden, Kometen, Feuerkugeln, Kp-Index und Sonneneruptionen.

📊 ALLES EXPORTIEREN
Überflüge, Pläne, Bahndaten, Ephemeriden und Starts als Excel (.xlsx) oder CSV speichern oder teilen — oder einen Screenshot des Globus.

👁 HIMMELSANSICHT · 🌐 10 SPRACHEN · 🔗 QUELLE ZU JEDEM WERT

10 Tage alles gratis. Danach bleiben Globus, ISS, Starts und Himmelsereignisse kostenlos; den Rest einmalig freischalten — kein Abo, keine Werbung, kein Konto.

Nicht für operative oder sicherheitskritische Zwecke.""",
notes="Neu: Export als Excel/CSV/Screenshot, Nutzlast- und Missionsinfos, HPOP-Bahn aus Zustandsvektor, Überflüge und Starts in den Kalender, schnellere Suche.",
)

L["pt-BR"] = dict(
title="XCosmo: rastreador satélites",
short="Satélites e detritos ao vivo: passagens, alertas de colisão e lançamentos.",
full="""O XCosmo acompanha ao vivo tudo o que orbita a Terra, em um globo holográfico 3D.

🛰 CADA OBJETO, AO VIVO
Milhares de satélites, a ISS e a Tiangong, estágios de foguete e nuvens de detritos, calculados no seu celular com o modelo padrão SGP4 a partir de dados orbitais oficiais (CelesTrak). Filtre LEO · MEO · GEO · HEO, satélites · detritos · foguetes, ou famílias como ISRO, Starlink, OneWeb, navegação e meteorologia. Toque num objeto para ver órbita, trilha e cobertura.

⏱ O QUE PASSOU SOBRE VOCÊ — E O QUE VAI PASSAR
Escolha qualquer lugar (GPS, cidade ou coordenadas) e horário: todas as passagens em ±1, 6, 12 ou 24 h ou nos próximos 3 dias, com direção, elevação máxima, duração e visibilidade a olho nu. Contagem regressiva, mapa do céu, adicionar à agenda e máquina do tempo de ±12 h.

🔎 BUSCA + CARGA ÚTIL E MISSÃO
Digite "Starlink", "Cartosat" ou um número NORAD. Posição ao vivo, elementos orbitais, TLE (copie com um toque), dono, lançamento — e o que ele carrega: carga útil, instrumentos, operador, fabricante e missão (Wikipédia/Wikidata, no seu idioma quando houver).

🧮 ÓRBITA A PARTIR DE VETOR DE ESTADO (HPOP)
Informe posição e velocidade ou elementos orbitais numa época (J2000, TEME ou ECEF). Um propagador numérico de alta precisão (gravidade EGM96 até 70×70, Sol e Lua, arrasto, pressão de radiação) calcula a órbita, a reentrada e as passagens e a desenha no globo.

📡 ESTAÇÕES TERRENAS · 🛡 VIGILÂNCIA DE COLISÕES
Horários AOS/LOS em estações da ISRO, do mundo ou suas. Fixe satélites e o XCosmo os compara com todo o catálogo público (CelesTrak SOCRATES): aproximações, distância e probabilidade, mais alertas de manobra e reentrada.

🚀 LANÇAMENTOS · ☄️ CÉU · 🌞 CLIMA ESPACIAL
Todos os lançamentos com contagem e alertas; chuvas de meteoros, eclipses, asteroides próximos, cometas, bólidos, índice Kp e erupções solares.

📊 EXPORTE TUDO
Salve ou compartilhe passagens, horários, dados orbitais, efemérides e lançamentos em Excel (.xlsx) ou CSV, ou uma captura do globo.

👁 VISÃO DO CÉU · 🌐 10 IDIOMAS · 🔗 FONTE EM CADA NÚMERO

Grátis por 10 dias com tudo. Depois o globo, a ISS, os lançamentos e os eventos do céu continuam grátis; desbloqueie o resto uma vez — sem assinatura, anúncios ou conta.

Não se destina a uso operacional ou crítico para a segurança.""",
notes="Novo: exportar para Excel/CSV/captura, informações de carga útil e missão, órbita HPOP a partir de vetor de estado, passagens e lançamentos na agenda, busca mais rápida.",
)

L["ru-RU"] = dict(
title="XCosmo: трекер спутников",
short="Все спутники и обломки онлайн: пролёты, угрозы столкновений, запуски.",
full="""XCosmo в реальном времени показывает всё, что вращается вокруг Земли, на голографическом 3D-глобусе.

🛰 КАЖДЫЙ ОБЪЕКТ ОНЛАЙН
Тысячи спутников, МКС и «Тяньгун», ступени ракет и облака обломков — расчёт на телефоне по стандартной модели SGP4 из официальных орбитальных данных (CelesTrak). Фильтры НОО · СОО · ГСО · ВЭО, спутники · обломки · ступени, семейства ISRO, Starlink, OneWeb, навигация и метео. Нажмите на объект — орбита, трасса и зона видимости.

⏱ ЧТО ПРОЛЕТЕЛО НАД ВАМИ — И ЧТО ПРОЛЕТИТ
Любое место (GPS, город или координаты) и время: все пролёты за ±1, 6, 12, 24 ч или ближайшие 3 дня — направление, максимальная высота, длительность и видимость невооружённым глазом. Обратный отсчёт, карта неба, добавление в календарь и машина времени ±12 ч.

🔎 ПОИСК + ПОЛЕЗНАЯ НАГРУЗКА И ЗАДАЧИ
Введите «Starlink», «Cartosat» или номер NORAD. Положение онлайн, элементы орбиты, TLE (копирование в одно касание), владелец, запуск — и что на борту: полезная нагрузка, приборы, оператор, изготовитель и задачи (Википедия/Wikidata, на вашем языке, если есть).

🧮 ОРБИТА ПО ВЕКТОРУ СОСТОЯНИЯ (HPOP)
Задайте положение и скорость или элементы орбиты на эпоху (J2000, TEME или ECEF). Высокоточный численный прогноз (гравитация EGM96 до 70×70, Солнце и Луна, торможение, давление излучения) рассчитает орбиту, вход в атмосферу и пролёты и покажет на глобусе.

📡 НАЗЕМНЫЕ СТАНЦИИ · 🛡 КОНТРОЛЬ СБЛИЖЕНИЙ
Расписания AOS/LOS для станций ISRO, мировых или своих. Закреплённые спутники проверяются по всему открытому каталогу (CelesTrak SOCRATES): сближения, расстояние, вероятность, а также манёвры и сход с орбиты.

🚀 ЗАПУСКИ · ☄️ НЕБО · 🌞 КОСМИЧЕСКАЯ ПОГОДА
Все запуски с отсчётом и напоминаниями; метеорные потоки, затмения, сближающиеся астероиды, кометы, болиды, индекс Kp и вспышки на Солнце.

📊 ЭКСПОРТ ЧЕГО УГОДНО
Сохраняйте и отправляйте пролёты, расписания, орбитальные данные, эфемериды и запуски в Excel (.xlsx) или CSV — или снимок глобуса.

👁 ВИД НЕБА · 🌐 10 ЯЗЫКОВ · 🔗 ИСТОЧНИК У КАЖДОГО ЧИСЛА

10 дней всё бесплатно. Затем глобус, МКС, запуски и небесные события остаются бесплатными; остальное открывается разовой покупкой — без подписки, рекламы и аккаунта.

Не предназначено для оперативного или критичного для безопасности применения.""",
notes="Новое: экспорт в Excel/CSV/снимок, сведения о полезной нагрузке, орбита HPOP по вектору состояния, пролёты и запуски в календарь, быстрый поиск.",
)

L["ar"] = dict(
title="XCosmo: متتبع الأقمار الصناعية",
short="كل الأقمار والحطام مباشرة: العبور فوقك، تنبيهات التصادم، الإطلاقات.",
full="""يتتبع XCosmo كل ما يدور حول الأرض مباشرةً على كرة أرضية ثلاثية الأبعاد بأسلوب هولوغرافي.

🛰 كل جسم، مباشرة
آلاف الأقمار الصناعية ومحطة الفضاء الدولية وتيانغونغ ومراحل الصواريخ وسحب الحطام، تُحسب على هاتفك بنموذج SGP4 القياسي من بيانات المدارات الرسمية (CelesTrak). صفِّ حسب LEO · MEO · GEO · HEO أو الأقمار · الحطام · الصواريخ أو عائلات مثل ISRO وStarlink وOneWeb والملاحة والطقس. المس أي جسم لترى مداره ومساره الأرضي وتغطيته.

⏱ ما مرّ فوقك — وما سيمر
اختر أي مكان (GPS أو مدينة أو إحداثيات) وأي وقت: كل العبور خلال ±1 أو 6 أو 12 أو 24 ساعة أو الأيام الثلاثة القادمة، مع الاتجاه وأقصى ارتفاع والمدة وإمكانية الرؤية بالعين. عدّ تنازلي وخريطة سماء وإضافة إلى التقويم وآلة زمن ±12 ساعة.

🔎 البحث + الحمولة والمهمة
اكتب "Starlink" أو "Cartosat" أو رقم NORAD. الموقع المباشر والعناصر المدارية وTLE (نسخ بلمسة) والمالك والإطلاق — وما يحمله: الحمولة والأجهزة والمشغل والصانع والمهمة (ويكيبيديا/ويكي بيانات، بلغتك إن وُجدت).

🧮 مدار من متجه الحالة (HPOP)
أدخل الموقع والسرعة أو العناصر المدارية عند زمن مرجعي (J2000 أو TEME أو ECEF). يحسب مُنتشِر عددي عالي الدقة (جاذبية EGM96 حتى 70×70، الشمس والقمر، السحب، ضغط الإشعاع) المدار والعودة للغلاف الجوي والعبور ويرسمه على الكرة.

📡 المحطات الأرضية · 🛡 مراقبة التصادم
جداول AOS/LOS لمحطات ISRO أو العالم أو محطتك. ثبّت الأقمار ليقارنها XCosmo بالفهرس العام كاملاً (CelesTrak SOCRATES): الاقترابات والمسافة والاحتمال، مع تنبيهات المناورة والعودة.

🚀 الإطلاقات · ☄️ السماء · 🌞 طقس الفضاء
كل الإطلاقات مع العد والتنبيهات؛ زخات الشهب والكسوف والخسوف والكويكبات القريبة والمذنبات والكرات النارية ومؤشر Kp والتوهجات الشمسية.

📊 صدّر أي شيء
احفظ أو شارك العبور والجداول وبيانات المدار والتقاويم الفلكية والإطلاقات بصيغة Excel (.xlsx) أو CSV — أو لقطة للكرة.

👁 عرض السماء · 🌐 10 لغات · 🔗 مصدر لكل رقم

مجاني 10 أيام بكل الميزات. بعدها تبقى الكرة ومحطة الفضاء والإطلاقات وأحداث السماء مجانية؛ افتح البقية مرة واحدة — بلا اشتراك أو إعلانات أو حساب.

غير مخصص للاستخدام التشغيلي أو الحرج للسلامة.""",
notes="جديد: تصدير إلى Excel/CSV/لقطة شاشة، معلومات الحمولة والمهمة، مدار HPOP من متجه الحالة، إضافة العبور والإطلاقات إلى التقويم، بحث أسرع.",
)

L["zh-CN"] = dict(
title="XCosmo：卫星追踪",
short="实时追踪所有卫星和碎片：过境预报、碰撞预警、发射信息。",
full="""XCosmo 在全息风格的 3D 地球上实时追踪所有环绕地球运行的物体。

🛰 每个物体，实时呈现
数千颗卫星、国际空间站与天宫、火箭残骸和碎片云，基于官方轨道数据（CelesTrak）用标准 SGP4 模型在手机上计算。按 LEO · MEO · GEO · HEO、卫星 · 碎片 · 火箭残骸，或 ISRO、Starlink、OneWeb、导航、气象等系列筛选。点击任一物体即可查看轨道、星下点轨迹和覆盖范围。

⏱ 头顶飞过了什么——将飞过什么
任选地点（GPS、城市或坐标）和时间：±1、6、12、24 小时或未来 3 天的全部过境，含升起/落下方向、最大仰角、时长和肉眼可见性。实时倒计时、天空图、添加到日历，以及地球上的 ±12 小时时光机。

🔎 搜索 + 载荷与任务
输入“Starlink”“Cartosat”或 NORAD 编号。每个物体显示实时位置、轨道根数、TLE（一键复制）、所属方和发射信息——以及它搭载了什么：载荷、仪器、运营方、制造商和任务（维基百科/维基数据，尽可能使用你的语言）。

🧮 由状态向量求轨道（HPOP）
输入某历元的位置和速度或轨道根数（J2000、TEME 或 ECEF）。高精度数值预报器（EGM96 引力场最高 70×70、日月引力、大气阻力、太阳光压）计算轨道、再入和过境，并绘制在地球上。

📡 地面站计划 · 🛡 碰撞监视
ISRO 地面站、全球站点或自定义站点的 AOS/LOS 计划。置顶卫星后，XCosmo 会对照整个公开目录（CelesTrak SOCRATES）检查：交会、最近距离、碰撞概率，以及变轨和再入提醒。

🚀 发射 · ☄️ 天象 · 🌞 空间天气
全球发射倒计时与提醒；流星雨、日月食、近地小行星、彗星、火流星、Kp 指数和太阳耀斑。

📊 随心导出
将过境、计划、轨道数据、星历和发射信息保存或分享为 Excel (.xlsx) 或 CSV，或保存地球截图。

👁 天空视图 · 🌐 10 种语言 · 🔗 每个数据都有来源

前 10 天全部免费。之后实时地球、空间站、发射和天象依旧免费；其余功能一次性解锁——无订阅、无广告、无需账号。

不适用于业务运行或安全关键用途。""",
notes="新功能：导出 Excel/CSV/截图、载荷与任务信息、由状态向量计算 HPOP 轨道、将过境和发射添加到日历、搜索更快。",
)

L["ja-JP"] = dict(
title="XCosmo：衛星トラッカー",
short="すべての衛星と宇宙ごみをライブ表示：上空通過、衝突警報、打ち上げ情報。",
full="""XCosmo は地球を周回するあらゆる物体を、ホログラフィックな 3D 地球儀上でリアルタイムに追跡します。

🛰 すべての物体をライブで
数千の衛星、ISS と天宮、ロケット機体、デブリ雲を、公式軌道データ（CelesTrak）から標準 SGP4 モデルで端末上で計算。LEO · MEO · GEO · HEO、衛星 · デブリ · ロケット、または ISRO、Starlink、OneWeb、測位、気象などのファミリーで絞り込み。物体をタップすると軌道、地上軌跡、可視範囲を表示します。

⏱ 頭上を通ったもの、これから通るもの
好きな場所（GPS、都市名、座標）と時刻を選ぶと、±1・6・12・24 時間または今後 3 日間のすべての通過を、方角、最大仰角、継続時間、肉眼での見え方とともに表示。カウントダウン、天空図、カレンダー追加、±12 時間のタイムマシンも。

🔎 検索＋ペイロードとミッション
「Starlink」「Cartosat」や NORAD 番号で検索。現在位置、軌道要素、TLE（ワンタップでコピー）、所有者、打ち上げ情報に加え、搭載ペイロード、機器、運用者、製造者、ミッション（Wikipedia/Wikidata、可能ならあなたの言語で）を表示します。

🧮 状態ベクトルから軌道（HPOP）
元期の位置・速度または軌道要素（J2000、TEME、ECEF）を入力。高精度数値プロパゲータ（EGM96 重力場 最大 70×70、太陽・月、大気抵抗、太陽輻射圧）が軌道、再突入、通過を計算し、地球儀に描きます。

📡 地上局スケジュール · 🛡 衝突監視
ISRO の局、世界の局、自分の局の AOS/LOS スケジュール。ピン留めした衛星を公開カタログ全体（CelesTrak SOCRATES）と照合し、接近、距離、確率、軌道変更や再突入を通知します。

🚀 打ち上げ · ☄️ 星空 · 🌞 宇宙天気
世界の打ち上げをカウントダウンと通知で。流星群、日食・月食、接近する小惑星、彗星、火球、Kp 指数、太陽フレア。

📊 なんでもエクスポート
通過予測、スケジュール、軌道データ、エフェメリス、打ち上げ情報を Excel (.xlsx) や CSV で保存・共有。地球儀のスクリーンショットも。

👁 スカイビュー · 🌐 10 言語 · 🔗 すべての数値に出典

10 日間すべて無料。その後もライブ地球儀、ISS、打ち上げ、天体イベントは無料。残りは一度の購入で解放 — サブスク、広告、アカウントなし。

業務用・安全上重要な用途には使用しないでください。""",
notes="新機能：Excel/CSV/スクリーンショットのエクスポート、ペイロードとミッション情報、状態ベクトルからの HPOP 軌道、通過と打ち上げをカレンダーに追加、検索の高速化。",
)

if __name__ == "__main__":
    import os
    here = os.path.dirname(os.path.abspath(__file__))
    ok = True
    for code, d in L.items():
        lens = (len(d["title"]), len(d["short"]), len(d["full"]), len(d["notes"]))
        bad = lens[0] > 30 or lens[1] > 80 or lens[2] > 4000 or lens[3] > 500
        ok &= not bad
        print(f"{code:6} title {lens[0]:2}/30  short {lens[1]:2}/80  full {lens[2]:4}/4000  notes {lens[3]:3}/500  {'TOO LONG' if bad else 'ok'}")
        with open(os.path.join(here, f"{code}.txt"), "w", encoding="utf-8") as f:
            f.write(f"Language: {code}\n\nAPP NAME (≤30):\n{d['title']}\n\nSHORT DESCRIPTION (≤80):\n{d['short']}\n\nFULL DESCRIPTION (≤4000):\n{d['full']}\n\nRELEASE NOTES 1.0 (≤500):\n{d['notes']}\n")
    raise SystemExit(0 if ok else 1)
