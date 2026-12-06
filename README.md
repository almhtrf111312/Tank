# Worta Tank Multiplayer

لعبة دبابات أندرويد باسم الحزمة `com.worta.tanks`، تتطلب أندرويد 8.0 أو أحدث وتعمل بالوضع العرضي.

**[تنزيل أحدث APK موقّع مباشرة](https://github.com/almhtrf111312/Tank/releases/download/latest-apk/tank-multiplayer.apk)** — يُحدّث بعد نجاح بناء `main` ونشره. ثبّت النسخة نفسها على جميع أجهزة اللعب الشبكي.

## التشغيل

ثبّت نفس APK على أجهزة اللاعبين، ثم اتصلوا بنفس شبكة الواي فاي. المضيف يفتح «غرف اللعب»، ويختار العدد والدم وينشئ غرفة. البقية يدخلون الرقم المكوّن من ست خانات ويضغطون «أنا جاهز». يبدأ المضيف عندما يكتمل العدد والجاهزية.

اللعبة تستضيف خادم الغرفة داخل التطبيق. اكتشاف المضيف يستخدم Android NSD، ونقل الرسائل يستخدم HTTP داخل الشبكة المحلية. الرسومات والأصوات واللعبة مضمّنة في التطبيق، ولا يحتاج اللعب إلى إنترنت أو تنزيل مكتبات. أبقِ تطبيق المضيف مفتوحًا أثناء المعركة. إعداد عزل الأجهزة في بعض الراوترات وشبكات الضيوف قد يمنع اكتشاف الغرف والتواصل.

يدعم اللعب جهازين أو ثلاثة أو أربعة أجهزة، واللعب بالتناوب على جهاز واحد، وخصم الكمبيوتر بثلاثة مستويات.

## المزامنة

الخادم يتحقق من الدور وهوية اللاعب والجاهزية. كل ضربة تحمل وضع الدبابة وقوة الرمي وبذرة الحساب. نتيجة الضرر والتضاريس النهائية تأتي من جهاز المضيف. تُعرض الرمية المتأخرة قبل تطبيق نتيجتها، وتحمل طلبات العميل معرّفًا لتجنب تكرار تنفيذها بعد إعادة المحاولة.

المضيف هو المرجع النهائي لنتيجة المعركة. الغرفة مخصّصة للعب بين أشخاص على شبكة موثوقة. رقم الغرفة يسهّل الانضمام، وتُستخدم رموز جلسة عشوائية بعده. رمز الجلسة ونقل اللعبة يستخدمان HTTP محليًا.

## البناء على GitHub

ارفع محتويات هذا المجلد إلى فرع `main` في مستودع `Tank`. يجب أن تظهر الملفات `settings.gradle` و`app/` و`.github/` في جذر المستودع.

عند الدفع إلى `main` يبدأ Workflow باسم **Build Tank Multiplayer APK**. يمكن تشغيله أيضًا من **Actions → Build Tank Multiplayer APK → Run workflow**.

ينشر Workflow البناء ملف APK موقّعاً واحداً في Artifact باسم `tank-android` (تنزيل Artifact من Actions يكون داخل ZIP)، ويحدّث رابط الإصدار المباشر أعلاه من فرع `main` فقط. يظل آخر ملف منشور متاحاً إذا فشل البناء قبل النشر. يصدر GitHub تلقائياً أرشيفات كود المصدر على صفحة الإصدارات؛ هذه ليست مخرجات Workflow. اختبارات PR والبناء التجريبي وLint في Workflow منفصل اسمه **Pull request validation**.
يزيد رقم البناء تلقائيًا مع رقم تشغيل GitHub Actions، ويُلحقه باسم الإصدار. لتغيير الإصدار الأساسي عدّل `baseVersion` في `app/build.gradle`. احتفظ بمفتاح التوقيع نفسه حتى تقبل الأجهزة التحديث فوق النسخة السابقة.

## التوقيع

كل تحديث يستخدم نفس الحزمة ومفتاح التوقيع. يُحفظ المفتاح خارج المستودع، ويستقبله GitHub Actions عبر Secrets التالية:

- TANK_KEYSTORE_BASE64
- TANK_KEYSTORE_PASSWORD
- TANK_KEY_ALIAS
- TANK_KEY_PASSWORD

عند غياب بيانات التوقيع يفشل بناء الإصدار ولا يُنشر APK. يفحص Workflow بصمة شهادة التوقيع قبل النشر. تغيير المفتاح يؤثر على تثبيت التحديث فوق الإصدارات السابقة.

## التحقق المنفّذ

- اجتازت وحدات Java الحقيقية اختبارات JSON، إنشاء الغرف والجاهزية، الانضمام المتزامن، حصر بدء المعركة بالمضيف، ترتيب الأدوار، رفض الرمي خارج الدور، الطلبات المكررة، إعادة اللعب وانتهاء الجلسة.
- اجتاز خادم HTTP نفسه اختبارًا فعليًا على JVM.
- اتصلت أربع نسخ من منطق اللعبة بخادم Java الفعلي ونجحت حركة الضيف باللمس، والرميات المتأخرة، وتطابق الأرض والدم، وانهيار نقطة الأرض الرفيعة.
- نجح بناء APK وفحص Android Lint على GitHub Actions في التشغيل رقم 2، للإصدار 1.0.1.2 ورقم البناء 102. جرى توقيع APK بالمفتاح المحفوظ خارج المستودع والتحقق منه بواسطة apksigner بنجاح وفق مخططي v2 وv3. لا تزال إضافة Secrets مطلوبة للتوقيع التلقائي للإصدارات المقبلة.
- اكتشاف NSD وWebView على هواتف أندرويد فعلية يحتاجان اختبارًا على الأجهزة. اختبار JVM لا يغطي واجهات Android.

تشغيل اختبارات الخادم محليًا يتطلب JDK 17 أو أحدث:

```bash
bash tests/run.sh
```

لبناء APK محليًا استخدم Android SDK 35 وGradle 8.11.1 وJDK 17:

```bash
gradle :app:assembleRelease :app:lintRelease
```

## 1.1.0 — Landscape arena update

- Android opens in sensor landscape only. Default health is 100%.
- The host simulates all tank movement and approves shots, damage and terrain. Guests send controls, receive smoothed positions and reconcile cumulative terrain history after delayed results.
- Transient transport failures retry the same request ID; sessions survive short interruptions (up to 150 seconds of client retries, server stale-player expiry 180 seconds). Keep the host app open. Closing/restarting the host still ends the room.
- Four-player teams pair red/green against blue/gold. Three-round tournaments keep scores, show rankings and support rematches with the same players. Room settings include trajectory preview visibility.
- Unsupported terrain islands collapse; narrow supports crumble under tanks. A persistent mine arms on the next turn. Shields and drilling shells remain available, including LAN play.
- Adjustable control size, opacity, horizontal/vertical offsets and swapped sides are saved in Android preferences. Quality settings limit visual effects without changing physics; vibration can be disabled. Engine sound, tread motion and damage smoke accompany movement and damage.
- AI uses trajectory search, weapon/repair choices and previous-shot correction, with distinct aiming error by difficulty.

Validation: `bash tests/run.sh` and `npm ci --prefix tests --ignore-scripts && python3 tests/run-game.py`. The latter runs four isolated game clients against the actual Java HTTP server and exercises authoritative movement, delayed/lost packet replies, damage/terrain reconciliation, teams, tournament results, terrain collapse, mines, AI and rendering. Android Wi-Fi discovery and physical-device interactions still need device testing.

## 1.1.1 — Named lobbies, explicit teams and live damage

- Nearby LAN rooms are listed by their UTF-8 names using Android NSD service attributes. Refresh runs while the room picker is open; tapping a room sends a join request without typing a code. The numeric room ID remains an optional fallback.
- Hosts approve or reject pending requests and can remove guests before starting. Pending guests cannot mark themselves ready or start playing.
- Players choose team one or team two before readiness. Each team holds at most two players; three-person rooms support 2 versus 1, and free-for-all remains available. Changing teams clears that player's readiness. Everyone receives the exact roster, names and team assignments at match start.
- The host now broadcasts each damage/heal event during the turn. Guests update HP and floating damage numbers immediately on receipt; final turn reconciliation still verifies HP and terrain.

Tests cover named room listing, click-to-join, admission restrictions/rejection, explicit team assignments and capacity, 2-versus-1 starts, and health events arriving exactly once before turn end. Physical Android Wi-Fi discovery still requires device testing. All players should install this version for the updated lobby protocol.

## 1.1.2 — Adaptive rendering, weapon balance and match lifecycle

- Auto quality starts at a maximum 1.25 device pixel ratio. Sustained slow RAF intervals switch to 1x resolution, 30 FPS drawing, fewer flat particles and less ambient weather. Fixed physics remains 60 Hz, and the minimap is refreshed less frequently. Explicit high quality remains available.
- The missile barrage is now named `وابل صواريخ`, fires three missiles for at most 30 direct damage per tank per attack, and uses 10 damage per missile. Cluster, plasma, volcano, meteor, laser, drill, sticky and triple attacks have lower damage and per-target attack budgets. Death bursts with zero damage no longer cause the previous minimum six damage. Fall damage remains independent.
- Android Back (including the modern gesture callback) asks for confirmation. Home/app-switch preserves the live WebView state and runs native room heartbeats for up to two minutes. This does not survive force-stop, process reclamation or closing the host. If the host is backgrounded, host-side physics may wait for its return.
- Each round lasts ten minutes. Room polls share the server deadline. At expiry the host ends the match and broadcasts the winner: highest remaining HP in free-for-all, or greatest total team HP; equal leaders draw.

Validation includes barrage count and accumulated damage, multi-hit weapon budgets, adaptive render scale/effect counts, timer expiry/ties and four-client agreement on the team winner. Actual Snapdragon 685 frame rate, physical-device background behavior and Wi-Fi discovery remain unmeasured.

## LAN protocol v2 (debug / PR only)

See [LAN_RECOVERY.md](docs/LAN_RECOVERY.md) for measured regressions, protocol changes, known limits and physical-device acceptance steps. This branch keeps named local rooms and host approval, adds manual local IPv4:port joining, and rejects protocol mismatches. IDs are six digits; NSD registration detects conflicting advertisements. No passwords or accounts are added.

Guest gameplay is rendered from authoritative host state (including projectiles and deaths); only the host simulates network physics/damage. Reconnection uses `/room/snapshot`, which includes a full RLE collision mask and atomic event cursor. Events are bounded to 512 entries / 512 KiB; regular terrain packets are acknowledged deltas, not match history. Offline and defeated player seats remain reserved until the room is explicitly closed. HTTP/1.1 connections are reused, with 700 ms long-poll, bounded response batches and a 10-second idle socket lifetime.

Debug measurements: `window.tankNetworkMetrics()` in the WebView and local-only `/room/diagnostics` on debuggable Android builds. Counters are bounded and contain sizes, durations, queue lengths and event retention; they do not contain player tokens or signing keys.

Run `bash tests/run.sh`, `npm ci --prefix tests --ignore-scripts`, `python3 tests/run-game.py`, and `TANK_FAKE_CLOCK=1 TANK_GAME_TEST=lan-recovery.cjs python3 tests/run-game.py`. The new workflow builds **debug**, signs with the existing repository key, and runs Android lint. It does not publish or merge a release.

## Version 1.3 — six seats / protocol 3
All LAN devices must run protocol 3. Rooms support 2–6 seats, up to three teams (maximum three seats per team), bots and multiple human seats on one connected device. In a vacant-seat menu the host chooses a bot or an approved player's device, name and team. A device controls its assigned seats when their turn begins; it becomes a spectator only after all its seats are defeated.

Safe teleport has three uses per tank and ignores fall/roll damage until the first landing. Tap an empty destination. Missile targets can be selected by tapping an enemy; target markers are shared with peers. Weapon inventory UI is hidden outside the local turn, without hiding the fired weapon. New seeded sky-obstacle and cave maps use the same collision geometry on every peer.

Automated feature checks: `TANK_GAME_TEST=six-features.cjs python3 tests/run-game.py` and `TANK_GAME_TEST=shared-seats.cjs python3 tests/run-game.py`. Real-phone performance and terrain corner cases still require device testing.

## Version 1.4 — compact lobby and defensive tools
Protocol 4 requires updating every LAN device. Options now contain Sound, Controls and Performance only. Empty seats default to Medium Computer with inline team/difficulty controls; the host can also edit an approved seat after adding it. Camera zoom-out and panning allow intentional space beyond world edges. Shield and Repair each have one use: Shield reduces damage without healing, expires at the start of the second owner turn after casting; Repair adds up to 35 HP without granting or refreshing Shield.

## 1.6.1 — Battle effects polish

- Muzzle sparks and smoke scale with the selected quality level. Cannon casings use the existing breech animation and its economic-mode budget rather than a second duplicate casing.
- Impacts gain an expanding ground ring and drifting dust. LAN guests see these effects once per impact, along with a restrained flash and shake outside economic mode. Guest particles now animate with the same cosmetic rules as the host.
- Guest tracks follow the interpolated tank movement instead of jumping on network updates; moving dust trails behind the direction of travel. Projectile ribbons have rounded joins, and reduced-motion mode suppresses hull bobbing.
- These are cosmetic changes: weapon damage, collision, terrain and the network protocol are unchanged. Low quality still reduces effects; hardware performance and Android WebView should be checked on real devices.

Run `TANK_GAME_TEST=visual-effects.cjs python3 tests/run-game.py` for the effects regression, in addition to the existing server and game tests.

## 1.6.2 — Controls and multiplayer polish

- Hold controls track each finger independently; charging is released only by the finger that started it. Guest aim buttons use the same angle limits as local controls.
- LAN guests use cinematic projectile and impact framing, while respecting manual camera movement. They hear and see the correct kind of firing feedback for utility weapons and rockets. The connection badge distinguishes reconnection from an active room.
- The AI checks actual laser range before choosing it. The minimap marks the active tank and projectiles, and mountain palettes vary by arena without changing terrain or spawning.
- Quick weapon buttons are reused between unchanged HUD updates and have accessible labels; exhausted weapons are disabled. Muting stops an active charging tone.

Automated coverage: `TANK_GAME_TEST=battle-polish.cjs python3 tests/run-game.py`, the existing LAN and gameplay regressions, and the Chromium layout test. Physical-device input, Wi-Fi and frame-rate testing are still required; no claim of measured mobile performance is made.

## 1.6.3 — Climbing, difficulty and wind

- Normal/easy is now labelled «سهل جداً», uses only the basic shell and has substantially less accurate aim. Medium uses a more limited arsenal and more accurate aim; hard can choose the full arsenal, with defense and teleport depending on the situation. Existing `normal` room settings remain compatible.
- Driving towards a steep wall grips and climbs it; driving away descends along it. The hull rotates with the wall, and grips remain while stationary. Controlled climbing uses less fuel than horizontal driving. An unsupported gap or a blocked ceiling can still stop the tank rather than letting it fly through terrain.
- A hit releases the wall grip, and existing knockback, falling and fall-damage rules apply. Thin terrain supports do not crumble during a peaceful aiming turn, but can crumble after damage or during a shot. Host authority and network protocol are unchanged.
- The charging bar moves 20% slower (on hosts and guests). A two-second, non-interactive centre-screen indicator shows the new wind direction and strength at each turn. Repeated network state does not replay it; reduced-motion settings suppress its transition.

Tests: `TANK_GAME_TEST=climb-ai.cjs python3 tests/run-game.py`, `TANK_GAME_TEST=climb-network.cjs python3 tests/run-game.py`, `TANK_GAME_TEST=wind-charge.cjs python3 tests/run-game.py`, plus existing server, network and browser regressions. The climbing model is an arcade grip, not a full rigid-body simulation; test actual touch, performance, terrain and Wi-Fi on Android devices.

## 1.7.0 — المدينة والثلوج والأسلحة الجديدة

- ساحتا المدينة المدمّرة والقمم الجليدية بتضاريس وخلفيات مختلفتين.
- الستار الدخاني يحجب منطقة الاصطدام بصرياً حتى نهاية دور اللاعب التالي دون إحداث ضرر أو تغيير التضاريس؛ لا يمنع التصويب آلياً. القذيفة المرتدة ترتد مرة عن التضاريس وتنفجر عند الاصطدام التالي أو إصابة دبابة مباشرة.
- تتم محاكاة التأثيرات ومدة الدخان على المضيف ومزامنتها مع الضيوف واستعادة حالتها عند إعادة الاتصال. يتطلب بروتوكول الشبكة 7 تحديث كل الأجهزة.
- يلزم اختبار الأجهزة الفعلية للتأكد من اللمس والأداء والاتصال عبر Wi-Fi.

## 1.8.0 — توقيت الكمبيوتر والمسارات والحدود

- يوجّه الكمبيوتر مدفعه تدريجياً نحو هدفه لمدة ثانيتين تقريباً قبل الإطلاق، ويُحافظ على المشهد بعد هجمته لمدة لا تقل عن ثانيتين بعد انتهائها. تظهر هوية صاحب الدور على المضيف والضيف.
- تتحرك الدبابات على مسارات منحنية وحواف شديدة الانحدار وحتى الأسطح المقلوبة عندما تتوفر مساحة ودعم متصل؛ الضربة تفك التشبث وتسمح بالسقوط والضرر. الوقود موحد للمسافة على الأرض والجدران: نحو 200 وحدة عالم لكل دور ممتلئ. قد تتوقف الدبابة عند نفاد الوقود أو فجوة غير مدعومة أو ممر أضيق من جسمها.
- تظهر ألواح ثابتة منفصلة على جانبي الساحة وسقفها. تنعكس المقذوفات والصواريخ عند حدود العالم كاملة، بما في ذلك الفراغات غير المرئية بين الألواح، حتى لا تغادر الساحة. ينعكس مركّب السرعة العمودي مع احتفاظه بـ90%، أما الموازي فلا يتغير. أشعة الليزر الفورية ليست مقذوفات ولا تنعكس. تُنهى المقذوفات العالقة بعد 15 ثانية تقريباً.
- تعمل المحاكاة على المضيف وتُرسل أوضاع الدبابات والارتدادات للضيوف. يتطلب بروتوكول الشبكة 8 تحديث جميع الأجهزة. اختبارات الهواتف الفعلية والـWi-Fi والأداء ما زالت ضرورية.

## 1.8.1 — نزول اقتصادي وألواح متباعدة

- يبقى استهلاك الصعود والأرض المستوية كما هو، وينخفض تدريجياً حسب مقدار النزول، حتى 20٪ عند النزول العمودي.
- نُقلت الألواح الجانبية إلى 80 وحدة خارج حافة الأرض، والألواح العليا إلى 240 وحدة فوقها. ترتد القذائف والصواريخ عن الألواح المرسومة فقط؛ المرور من الفراغ ينهي المقذوف خارج الساحة دون انفجار أو ضرر. لا يتغير سلوك الأسلحة المرتدة الخاصة عند اصطدامها بالتضاريس.
- حسابات الرؤية للكمبيوتر واللعب الشبكي تستخدم مواضع الألواح نفسها. يلزم تثبيت إصدار بروتوكول الشبكة 9 على كل الأجهزة. الاختبارات الآلية لا تغني عن تجربة أجهزة Android الفعلية.

## 1.9.0 — الجزيرة البركانية والواحة

- ساحة جزيرة بركانية بخلفية بحر وحمم، وساحة واحة صحراوية بالنخيل والآثار؛ الخلفيات للزينة ولا تضيف ضرراً عشوائياً.
- قنبلة التجميد تسبب حتى 18 ضرراً وتحدّ وقود الأعداء في نطاق الانفجار إلى 70٪ في دورهم التالي فقط، دون إصابة الحلفاء بتأثير التجميد. لا يتراكم التخفيض، ولا يمنع الإطلاق.
- القنبلة المتدحرجة تتدحرج على التضاريس وتنفجر بعد ثانيتين أو عند ملامسة خصم، بحد أقصى 28 ضرراً للهجمة. تستطيع إصابة الخصم مباشرة في الهواء أيضاً.
- رفعت الألواح العليا إلى 320 وحدة فوق حافة الخريطة؛ لا تزال القذائف تعبر الفراغات. محاكاة الأسلحة وحالة التجميد مرجعها المضيف وتُستعاد بعد انقطاع الاتصال. يلزم تثبيت بروتوكول الشبكة 10 على جميع الأجهزة. اختبارات Android وWi-Fi الفعلية لا تزال مطلوبة.

## 1.10.0 — الدرع المقسّم

استُبدل الدرع بقبة طاقة من ثلاثة أقواس مستوحاة من نموذج الدرع المرفق، مع ثغرتين علويتين. أبعاده متناسبة مع حجم دبابة اللعبة: نصف قطر النموذج 120 وسماكته 8 نسبة إلى دبابة عرضها 90، بزوايا 62 للقطعة العليا و32 لكل ثغرة. يميل الدرع مع الدبابة.

المقذوف القادم من الخارج يُصدّ عند اصطدامه بقطعة مضيئة دون انفجار أو ضرر؛ تظهر شرارة الصد محلياً وللضيوف. القذائف العابرة للثغرات أو المنطلقة من داخل القبة تؤثر بضرر كامل، كما لا يحمي الدرع من ضرر السقوط. يستمر حتى بداية الدور الثاني لصاحبه، كما في السابق. البروتوكول 11 ويتطلب تحديث جميع أجهزة LAN.

## 1.10.1 — تحسين القبة

أصبح القوس العلوي 100°، والقوسان الجانبيان أقصر، والفتحتان أضيق (24° لكل منهما) ومائلتين أكثر نحو الجانبين؛ مساحة الاصطدام هي نفسها المرسومة. يحجب الدرع المقذوف الأسود والليزر عند اصطدامهما بالأقواس؛ ولا يسحب الثقب الأسود الخارجي الدبابة عبر قوس يحجبه، كما يحجب القوس ضرر انفجاره. تبقى الثغرات والهجمات من داخل الدرع نقاط ضعف. اللعب الشبكي يتطلب إصدار البروتوكول 12 على جميع الأجهزة.
