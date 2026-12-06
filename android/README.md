# seemsfunny Android Applications

Το προσωπικό Android APK προορίζεται να είναι η native έκδοση του οικοσυστήματος Applications. Οι browser/PWA εκδόσεις παραμένουν διαθέσιμες στους υπόλοιπους χρήστες.

## Native αρχιτεκτονική

- Το launcher activity είναι το `NativeApplicationActivity` με Jetpack Compose και native πλοήγηση.
- Οι 12 ενότητες Applications έχουν native Compose οθόνες και repositories: Admin, Ποδηλασία, Δραστηριότητα, Δρομολόγια, Υπενθυμίσεις, Πάρκινγκ, Καιρός, Πρόγραμμα TV, Προβλέψεις, Αποθήκη, Άδειες και Προσωπικό.
- Στα παιχνίδια περιλαμβάνονται μόνο Sudoku και Reversi. Έχουν native engines, κανόνες/help dialogs, notes/undo, AI, hints, timers, αποκατάσταση παύσης, local persistence και βασικά statistics· η πλήρης αντιπαραβολή και οι δοκιμές εκκρεμούν.
- Το legacy WebView `HomeActivity` και η εξάρτηση WebKit έχουν αφαιρεθεί. Το `DashboardActivity` είναι Compose-native.
- Οι εφαρμογές web/PWA δεν πρέπει να τροποποιούνται για τις ανάγκες του προσωπικού APK, εκτός αν απαιτείται συμβατή αλλαγή σε κοινό backend.

## Υπάρχουσες native λειτουργίες

- Κοινό native launcher, dark Compose theme και native navigation.
- Native Admin, Voltes, Activity, Dromologia, Reminder, Parking, Kairos, TV Guide, Predictions, Warehouse, Adeies και Staff screens.
- Shared authentication/session repository για τις ενότητες που χρησιμοποιούν το κοινό Predictions identity.
- Health Connect: βήματα, καρδιακοί παλμοί, παλμοί ηρεμίας, SpO₂, ύπνος, ενεργές θερμίδες, συνεδρίες άσκησης και απόσταση, με βάση τα δικαιώματα και τα δεδομένα που παρέχουν οι πηγές.
- Τοπικό ιδιωτικό ιστορικό Activity, εισαγωγή JSON / Apple Health XML / κρυπτογραφημένου ACTIVITY backup, εξαγωγή JSON / CSV / κρυπτογραφημένου backup και διαγραφή ιστορικού.
- Ασφαλής σύνδεση Activity με Ποδηλασία μέσω OTP και κρυπτογραφημένη αποθήκευση token.
- Προγραμματισμένος συγχρονισμός ημερήσιων βημάτων.
- Native Admin έλεγχος διαθεσιμότητας των δημοσιευμένων εφαρμογών και τελευταίων ενημερώσεων GitHub.
- Native Voltes route-template editor, trash recovery, historical ride entry και rider/group statistics.
- Native Apothiki first-start time statistics και CSV export περιόδου.
- Native FCM receiver με module deep links και αυτόματη ενημέρωση APK. Υπάρχει native εγγραφή/αποστολή για Voltes, Predictions, Admin backup/Keep Alive, Δρομολόγια και Αποθήκη. Οι υπάρχοντες dispatchers Δρομολογίων και Αποθήκης στέλνουν πλέον και σε native συσκευές, παράλληλα με Web Push για browser χρήστες. Απαιτείται `google-services.json` για το package `gr.seemsfunny.applications`· οι Υπενθυμίσεις χρησιμοποιούν προς το παρόν τοπικές WorkManager ειδοποιήσεις.

## Εκκρεμότητες πριν από το 100%

Η αναλυτική κατάσταση βρίσκεται στα:
- [NATIVE_MIGRATION_AUDIT.md](NATIVE_MIGRATION_AUDIT.md)
- [NATIVE_PARITY_MATRIX.md](NATIVE_PARITY_MATRIX.md)

Κρίσιμα σημεία:
1. Λειτουργική αντιπαραβολή κάθε native οθόνης με όλες τις λειτουργίες του αντίστοιχου source repository και του live backend.
2. Έλεγχος ρόλων, συνεδριών, δικαιωμάτων και κοινών δεδομένων μεταξύ Voltes, Predictions, Δρομολογίων, Αποθήκης, Αδειών και Προσωπικού.
3. Προσθήκη `google-services.json` από Firebase για το ακριβές package ID και ολοκλήρωση native server dispatch για Reminder. Τα Admin backup/Keep Alive, Predictions, Δρομολόγια και Αποθήκη έχουν πλέον native FCM actions/dispatch, αλλά η πραγματική συσκευή δεν μπορεί να τα επαληθεύσει χωρίς το Firebase configuration.
4. Έλεγχος των Sudoku / Reversi έναντι των αρχικών engines, συμπεριλαμβανομένων undo, pause, timers, hints, difficulty, statistics και persistence.
5. Tests για κάθε λειτουργία, καθώς και επιβεβαίωση ότι κανένα άλλο παιχνίδι δεν εμφανίζεται.
6. Έλεγχος build/manifest/signature και Android 15 UI tests μετά τις τελευταίες αλλαγές. Το τελευταίο επιτυχημένο signed build προηγήθηκε της αφαίρεσης του WebView και των πρόσφατων native αλλαγών.

## Συμβατότητα ρολογιών

Η Δραστηριότητα διαβάζει τα δεδομένα που εκθέτουν οι εφαρμογές κατασκευαστών μέσω Health Connect ή μέσω υποστηριζόμενων imports. Δεν υπάρχει καθολική απευθείας σύνδεση Bluetooth για κάθε ρολόι. Για να εμφανιστούν δεδομένα, η εφαρμογή του ρολογιού πρέπει να τα συγχρονίζει στο Health Connect ή να παρέχεται συμβατό export. Δεν γίνεται εισαγωγή GPS διαδρομών.

## Build

Με JDK 17 και Android SDK 36:
```sh
gradle :app:assembleDebug
```

Το GitHub Actions workflow `.github/workflows/android-apk.yml` εκτελείται χειροκίνητα. Όταν ολοκληρωθεί η μεταφορά και κλείσουν τα source-to-native acceptance criteria, θα εκτελεστεί το συνολικό build, Android 15 instrumentation tests και η δημιουργία μόνιμα υπογεγραμμένου APK.

## Κανόνας ολοκλήρωσης

Δεν δηλώνεται 100% επειδή υπάρχουν native οθόνες ή επειδή περνάει το Gradle build. Απαιτούνται 100% αντιστοίχιση του ελεγμένου feature checklist, tests για τις αποδεκτές λειτουργίες, απουσία WebView/remote iframe ως υλοποίησης των 12 ενοτήτων και επιτυχές τελικό signed APK. Η τελική δοκιμή με το πραγματικό ρολόι και τα βίντεο από το κινητό γίνεται από τον χρήστη μετά την παράδοση του APK.
