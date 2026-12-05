package gr.seemsfunny.activitybridge

enum class NativeModule(
    val route: String,
    val title: String,
    val subtitle: String,
    val symbol: String
) {
    ADMIN("admin", "Admin", "Διαχείριση συστήματος", "⚙"),
    VOLTES("voltes", "Ποδηλασία", "Βόλτες, μέλη και ποδήλατα", "🚴"),
    ACTIVITY("activity", "Δραστηριότητα", "Health Connect και ιστορικό", "⌚"),
    DOULEIA("douleia", "Δρομολόγια", "Ημερήσιο πρόγραμμα και ιστορικό", "🚚"),
    REMINDER("reminder", "Υπενθυμίσεις", "Τοπικές και επαναλαμβανόμενες", "🔔"),
    PARKING("parking", "Πάρκινγκ", "Θέση αυτοκινήτου και χάρτης", "P"),
    KAIROS("kairos", "Καιρός", "Πρόγνωση και ώρες ποδηλασίας", "☀"),
    TV_GUIDE("tvguide", "Πρόγραμμα τηλεόρασης", "Κανάλια και τρέχον πρόγραμμα", "▣"),
    PREDICTIONS("predictions", "Προβλέψεις", "Ιδιωτικό παιχνίδι και λογαριασμός", "◎"),
    APOTHIKI("apothiki", "Αποθήκη", "Εργασίες και δρομολόγια", "▤"),
    ADEIES("adeies", "Άδειες", "Προσωπικό και άδειες", "▦"),
    STAFF("staff", "Προσωπικό", "Κοινό μητρώο εργαζομένων", "♙"),
    SUDOKU("sudokufunny", "Sudoku", "Sudoku 9×9", "▦"),
    REVERSI("reversifunny", "Reversi", "Παιχνίδι Reversi", "●");

    companion object {
        val applicationModules = entries.filter { it !in setOf(SUDOKU, REVERSI) }
        val retainedGames = listOf(SUDOKU, REVERSI)
        val allIncluded = applicationModules + retainedGames
    }
}
