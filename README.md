# Applications — seemsfunny

Η κεντρική εφαρμογή συγκεντρώνει τις εφαρμογές του οικοσυστήματος σε ένα σημείο. Το Android APK ανοίγει το ίδιο hub μέσα σε ασφαλές WebView και προσθέτει την ενσωματωμένη native λειτουργία «Δραστηριότητα» με Health Connect.

## Ενότητες

1. Admin
2. Ποδηλασία
3. Δραστηριότητα
4. Δρομολόγια
5. Υπενθυμίσεις
6. Πάρκινγκ
7. Καιρός
8. Πρόγραμμα τηλεόρασης
9. Προβλέψεις
10. Αποθήκη
11. Άδειες
12. Προσωπικό
13. Παιχνίδια — προς το παρόν μόνο SudokuFunny και ReversiFunny

Οι εφαρμογές web/PWA παραμένουν ανεξάρτητες. Η ενσωμάτωση στο Applications δεν μεταφέρει ούτε αλλάζει τους λογαριασμούς ή τα δεδομένα τους.

## Website

https://seemsfunny21.github.io/applications/

## Android APK

Η native εφαρμογή Ζelda (v2.3, versionCode 23, ελληνικό Ζ στο όνομα) ανοίγει κατευθείαν το Zelda Traveler με συγχρονισμό βημάτων Health Connect και δημοσιεύεται ως zelda.apk στο Release latest:
https://github.com/seemsfunny21/applications/releases/download/latest/zelda.apk

Είναι η εξέλιξη του Activity APK με ίδιο package (`gr.seemsfunny.activitybridge`) και ίδια μόνιμη υπογραφή, οπότε εγκαθίσταται πάνω από το v2.2 κρατώντας δεδομένα, δικαιώματα και widgets. Το ίδιο ακριβώς υπογεγραμμένο αρχείο δημοσιεύεται και ως activity.apk, επειδή ο έλεγχος αναβάθμισης των εγκατεστημένων v2.2 δέχεται μόνο αυτό το URL:
https://github.com/seemsfunny21/applications/releases/download/latest/activity.apk

Περιλαμβάνει:
- Native Δραστηριότητα με Health Connect.
- Ασφαλή σύνδεση Activity με το προφίλ Ποδηλασίας μέσω προσωρινού κωδικού μίας χρήσης.
- Ξεχωριστό κρυπτογραφημένο Zelda player-session token στο Android Keystore όταν ο χρήστης επιλέγει «ΝΑΙ, ΝΑ ΜΕ ΘΥΜΑΤΑΙ».
- Ξεχωριστά credentials για Zelda player, Zelda paired device και Voltes member· δεν ανταλλάσσονται μεταξύ τους.
- Τοπικό ιστορικό μετρήσεων και προγραμματισμένο συγχρονισμό.
- Αποστολή ημερήσιων βημάτων στην Ποδηλασία και στο Zelda χωρίς κοινό token.

## Build και έλεγχοι

Το GitHub Actions δημιουργεί το υπογεγραμμένο Ζelda APK στο Release `latest` με όνομα `zelda.apk` (και πανομοιότυπο `activity.apk`). Το build του v2.3 επαληθεύει package versionCode 23, όνομα εφαρμογής «Ζelda», υπογραφή APK και Health Connect permissions και δημοσιεύει `activity-update.json` με versionCode, versionName, ακριβές APK URL και SHA-256 για τον έλεγχο αναβάθμισης μέσα στην εφαρμογή.

Οι αυτοματοποιημένοι Android UI έλεγχοι καλύπτουν τρεις-κουμπιών και gesture navigation, καθώς και περιστροφή σε landscape. Απαιτείται επιπλέον τελικός έλεγχος σε πραγματικό κινητό για συνδέσεις, Health Connect, συγχρονισμό, ειδοποιήσεις και λειτουργίες που εξαρτώνται από τη συσκευή.
