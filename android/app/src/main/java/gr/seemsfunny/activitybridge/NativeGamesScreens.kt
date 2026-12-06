package gr.seemsfunny.activitybridge

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

private val GameBg = Color(0xFF071426)
private val GameCard = Color(0xFF123456)
private val GameBlue = Color(0xFF70BFFF)
private val GameText = Color(0xFFF2F8FF)
private data class NativeSudokuPuzzle(val puzzle: List<Int>, val solution: List<Int>, val level: String)

private object NativeGameStore {
    private const val PREFS = "native-games-state-v1"
    fun load(context: Context, key: String): JSONObject? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key, null)
            ?.let { runCatching { JSONObject(it) }.getOrNull() }
    fun save(context: Context, key: String, value: JSONObject) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(key, value.toString()).apply()
    }
    fun clear(context: Context, key: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(key).apply()
    }
}

private fun JSONArray?.nativeIntList(expected: Int): List<Int>? {
    if (this == null || length() != expected) return null
    return (0 until length()).map { optInt(it, -1) }.takeIf { values -> values.all { it in 0..9 } }
}

private fun JSONArray?.nativeSignedIntList(expected: Int, minimum: Int, maximum: Int): List<Int>? {
    if (this == null || length() != expected) return null
    return (0 until length()).map { optInt(it, minimum - 1) }.takeIf { values -> values.all { it in minimum..maximum } }
}

private object NativeSudokuEngine {
    private const val FULL = 0x3FE
    private fun shuffle(values: List<Int>): List<Int> = values.shuffled()
    private fun solution(): List<Int> {
        val bands=shuffle((0..2).toList())
        val rows=bands.flatMap { b -> shuffle((0..2).toList()).map { b*3+it } }
        val stacks=shuffle((0..2).toList())
        val cols=stacks.flatMap { b -> shuffle((0..2).toList()).map { b*3+it } }
        val digits=shuffle((1..9).toList())
        fun pattern(r:Int,c:Int)=(r*3+r/3+c)%9
        return rows.flatMap { r -> cols.map { c -> digits[pattern(r,c)] } }
    }
    private fun countSolutions(input: List<Int>, limit: Int = 2): Int {
        if(input.size!=81 || input.any { it !in 0..9 }) return 0
        val board=input.toIntArray()
        val rows=IntArray(9); val cols=IntArray(9); val boxes=IntArray(9)
        for(i in 0 until 81) {
            val v=board[i]; if(v==0) continue
            val r=i/9; val c=i%9; val b=(r/3)*3+c/3; val bit=1 shl v
            if((rows[r] or cols[c] or boxes[b]) and bit != 0) return 0
            rows[r]=rows[r] or bit; cols[c]=cols[c] or bit; boxes[b]=boxes[b] or bit
        }
        var found=0
        fun visit() {
            if(found>=limit) return
            var best=-1; var bestMask=0; var bestCount=10
            for(i in 0 until 81) {
                if(board[i]!=0) continue
                val r=i/9; val c=i%9; val b=(r/3)*3+c/3
                val mask=FULL and (rows[r] or cols[c] or boxes[b]).inv()
                val count=Integer.bitCount(mask)
                if(count==0) return
                if(count<bestCount) { best=i; bestMask=mask; bestCount=count; if(count==1) break }
            }
            if(best<0) { found++; return }
            val r=best/9; val c=best%9; val b=(r/3)*3+c/3
            var digits=bestMask
            while(digits!=0 && found<limit) {
                val bit=digits and -digits; val v=Integer.numberOfTrailingZeros(bit)
                board[best]=v; rows[r]=rows[r] or bit; cols[c]=cols[c] or bit; boxes[b]=boxes[b] or bit
                visit()
                board[best]=0; rows[r]=rows[r] xor bit; cols[c]=cols[c] xor bit; boxes[b]=boxes[b] xor bit
                digits=digits and (digits-1)
            }
        }
        visit()
        return found
    }
    fun generate(level: String): NativeSudokuPuzzle {
        val clues=when(level) { "Εύκολο"->42; "Δύσκολο"->32; "Ειδικός"->28; else->36 }
        var best: NativeSudokuPuzzle?=null
        repeat(3) {
            val solved=solution()
            val puzzle=solved.toMutableList()
            for(i in (0 until 81).shuffled()) {
                if(puzzle.count { it!=0 }<=clues) break
                val old=puzzle[i]; puzzle[i]=0
                if(countSolutions(puzzle)!=1) puzzle[i]=old
            }
            val candidate=NativeSudokuPuzzle(puzzle.toList(),solved,level)
            if(best==null || candidate.puzzle.count { it!=0 } < best!!.puzzle.count { it!=0 }) best=candidate
            if(candidate.puzzle.count { it!=0 }<=clues) return candidate
        }
        return best!!
    }
    fun candidates(board: List<Int>, index: Int): List<Int> {
        if(index !in 0..80) return emptyList()
        val r=index/9; val c=index%9
        val used=mutableSetOf<Int>()
        for(k in 0..8) {
            used.add(board[r*9+k]); used.add(board[k*9+c])
            used.add(board[(r/3*3+k/3)*9+c/3*3+k%3])
        }
        return (1..9).filter { it !in used }
    }
}

@Composable
fun NativeSudokuScreen(context: Context, onBack: () -> Unit) {
    val saved = remember { NativeGameStore.load(context, "sudoku") }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    var puzzleNo by rememberSaveable { mutableIntStateOf(0) }
    var difficulty by rememberSaveable {
        mutableStateOf(saved?.optString("difficulty")?.takeIf { it in setOf("Εύκολο", "Κανονικό", "Μέτριο", "Δύσκολο", "Ειδικός") } ?: "Κανονικό")
    }
    var puzzle by remember {
        mutableStateOf(
            saved?.let {
                val givens = it.optJSONArray("puzzle")?.nativeIntList(81)
                val solution = it.optJSONArray("solution")?.nativeIntList(81)
                if (givens != null && solution != null) NativeSudokuPuzzle(givens, solution, difficulty) else null
            } ?: NativeSudokuEngine.generate(difficulty)
        )
    }
    var cells by remember { mutableStateOf(saved?.optJSONArray("cells")?.nativeIntList(81) ?: puzzle.puzzle) }
    var selected by rememberSaveable { mutableIntStateOf(saved?.optInt("selected", -1)?.coerceIn(-1, 80) ?: -1) }
    var notesMode by rememberSaveable { mutableStateOf(false) }
    var paused by rememberSaveable { mutableStateOf(saved?.optBoolean("paused", true) ?: true) }
    var seconds by rememberSaveable { mutableIntStateOf(saved?.optInt("seconds", 0)?.coerceAtLeast(0) ?: 0) }
    var errors by rememberSaveable { mutableIntStateOf(saved?.optInt("errors", 0)?.coerceAtLeast(0) ?: 0) }
    var undo by remember {
        mutableStateOf(buildList {
            val rows = saved?.optJSONArray("undo") ?: JSONArray()
            for (i in 0 until rows.length()) rows.optJSONArray(i)?.nativeIntList(81)?.let { add(it.toIntArray()) }
        })
    }
    var notes by remember {
        mutableStateOf(buildMap {
            val obj = saved?.optJSONObject("notes") ?: JSONObject()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val values = obj.optJSONArray(key)?.nativeIntList(obj.optJSONArray(key)?.length() ?: 0).orEmpty().filter { it in 1..9 }.toSet()
                key.toIntOrNull()?.takeIf { it in 0..80 && values.isNotEmpty() }?.let { put(it, values) }
            }
        })
    }
    var finished by rememberSaveable { mutableStateOf(saved?.optBoolean("finished", false) ?: false) }
    var started by rememberSaveable { mutableStateOf(saved?.optBoolean("started", false) ?: false) }
    var winRecorded by rememberSaveable { mutableStateOf(saved?.optBoolean("winRecorded", false) ?: false) }
    var showErrors by rememberSaveable { mutableStateOf(saved?.optBoolean("showErrors", true) ?: true) }
    var wins by remember { mutableIntStateOf(context.getSharedPreferences("native_sudoku_stats", Context.MODE_PRIVATE).getInt("wins", 0)) }
    var losses by remember { mutableIntStateOf(context.getSharedPreferences("native_sudoku_stats", Context.MODE_PRIVATE).getInt("losses", 0)) }
    var bestSeconds by remember { mutableIntStateOf(context.getSharedPreferences("native_sudoku_stats", Context.MODE_PRIVATE).getInt("best_" + difficulty, 0)) }

    LaunchedEffect(puzzle, cells, selected, notes, seconds, errors, finished, undo, difficulty, started, winRecorded, showErrors, paused) {
        val notesJson = JSONObject()
        notes.forEach { (index, values) -> notesJson.put(index.toString(), JSONArray(values.sorted())) }
        val undoJson = JSONArray()
        undo.forEach { undoJson.put(JSONArray(it.toList())) }
        NativeGameStore.save(context, "sudoku", JSONObject()
            .put("difficulty", difficulty)
            .put("puzzle", JSONArray(puzzle.puzzle))
            .put("solution", JSONArray(puzzle.solution))
            .put("cells", JSONArray(cells))
            .put("selected", selected)
            .put("notes", notesJson)
            .put("undo", undoJson)
            .put("seconds", seconds)
            .put("paused", paused)
            .put("errors", errors)
            .put("finished", finished)
            .put("started", started)
            .put("winRecorded", winRecorded)
            .put("showErrors", showErrors))
    }

    LaunchedEffect(paused, finished) {
        while (!paused && !finished) { delay(1000); seconds++ }
    }

    val clues = remember(puzzle) { puzzle.puzzle.map { it > 0 } }
    val complete = cells.all { it > 0 } && cells.indices.all { i ->
        val r=i/9; val c=i%9; val v=cells[i]
        (0..8).count { cells[r*9+it]==v }==1 &&
            (0..8).count { cells[it*9+c]==v }==1 &&
            (0..8).count { cells[(r/3*3+it/3)*9+c/3*3+it%3]==v }==1
    }
    LaunchedEffect(complete) {
        if (complete) {
            finished = true
            if (!winRecorded) {
                val prefs = context.getSharedPreferences("native_sudoku_stats", Context.MODE_PRIVATE)
                wins = prefs.getInt("wins", 0) + 1
                prefs.edit().putInt("wins", wins).apply()
                val oldBest = prefs.getInt("best_" + difficulty, 0)
                if (oldBest == 0 || seconds < oldBest) {
                    bestSeconds = seconds
                    prefs.edit().putInt("best_" + difficulty, seconds).apply()
                } else bestSeconds = oldBest
                winRecorded = true
            }
        }
    }

    fun startNew(level: String) {
        if (started && !finished) {
            losses += 1
            context.getSharedPreferences("native_sudoku_stats", Context.MODE_PRIVATE).edit().putInt("losses", losses).apply()
        }
        difficulty = level
        puzzleNo++
        puzzle = NativeSudokuEngine.generate(level)
        cells = puzzle.puzzle
        selected = -1
        seconds = 0
        errors = 0
        undo = emptyList()
        notes = emptyMap()
        finished = false
        started = false
        winRecorded = false
        bestSeconds = context.getSharedPreferences("native_sudoku_stats", Context.MODE_PRIVATE).getInt("best_" + level, 0)
    }

    Column(Modifier.fillMaxSize().background(GameBg).padding(12.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick=onBack) { Text("‹ Εφαρμογές") }
            Text("Sudoku", color=GameText, fontSize=22.sp, fontWeight=FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick={showHelp=true}) { Text("?") }
                TextButton(onClick={paused=!paused}) { Text(if(paused) "▶" else "Ⅱ") }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
            Text("Χρόνος: ${seconds/60}:${(seconds%60).toString().padStart(2,'0')}", color=GameText)
            Text("Λάθη: $errors", color=GameText)
        }
        Card(colors = CardDefaults.cardColors(containerColor = GameCard)) {
            Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Λυμένα: " + wins + " · Εγκαταλείψεις: " + losses, color = GameText, fontSize = 10.sp)
                Text("Ρεκόρ: " + if (bestSeconds > 0) ((bestSeconds/60).toString() + ":" + (bestSeconds%60).toString().padStart(2,'0')) else "—", color = GameBlue, fontSize = 10.sp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = showErrors, onCheckedChange = { showErrors = it })
            Text("Επισήμανση λανθασμένων αριθμών", color = GameText, fontSize = 10.sp)
        }

        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            listOf("Εύκολο","Κανονικό","Μέτριο","Δύσκολο","Ειδικός").forEach { level ->
                FilterChip(selected=difficulty==level,onClick={startNew(level)},label={Text(level)})
            }
        }
        if (paused) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment=Alignment.Center) { Text("Το παιχνίδι είναι σε παύση", color=GameText, fontSize=20.sp) }
        } else {
            Column(Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xFFB8CDE0), RoundedCornerShape(8.dp)).padding(2.dp)) {
                for (r in 0..8) Row(Modifier.weight(1f)) {
                    for (c in 0..8) {
                        val i=r*9+c
                        val value=cells[i]
                        val selectedCell=selected==i
                        Box(Modifier.weight(1f).fillMaxHeight().padding(0.5.dp)
                            .background(if(selectedCell) Color(0xFF3977AD) else if(clues[i]) Color(0xFFDAE8F4) else Color.White)
                            .clickable { selected=i }, contentAlignment=Alignment.Center) {
                            Text(if(value==0) (notes[i]?.sorted()?.joinToString("") ?: "") else value.toString(), color=if(clues[i]) Color(0xFF132B42) else if(showErrors && value>0 && value!=puzzle.solution[i]) Color(0xFFE05B68) else Color(0xFF1767A7), fontSize=if(value==0) 9.sp else 17.sp, fontWeight=if(clues[i]) FontWeight.Bold else FontWeight.Medium)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
                TextButton(onClick={notesMode=!notesMode}) { Text(if(notesMode) "Σημειώσεις: ON" else "Σημειώσεις: OFF") }
                TextButton(onClick={if(undo.isNotEmpty()){cells=undo.last().toList();undo=undo.dropLast(1)}}) { Text("↶ Αναίρεση") }
                TextButton(onClick={if(selected>=0 && !clues[selected]){undo=undo+arrayOf(cells.toIntArray());cells=cells.toMutableList().also{it[selected]=0}}}) { Text("⌫") }
            }
            LazyVerticalGrid(columns=GridCells.Fixed(9), modifier=Modifier.fillMaxWidth().height(46.dp), horizontalArrangement=Arrangement.spacedBy(3.dp)) {
                itemsIndexed((1..9).toList()) { _, n ->
                    Button(onClick={
                        if(selected>=0 && !clues[selected] && !finished) {
                            if (notesMode) {
                                started = true
                                val updated=notes.toMutableMap()
                                val values=updated[selected].orEmpty().toMutableSet()
                                if (!values.add(n)) values.remove(n)
                                if (values.isEmpty()) updated.remove(selected) else updated[selected]=values
                                notes=updated
                            } else {
                                started = true
                                undo=undo+listOf(cells.toIntArray())
                                val next=cells.toMutableList()
                                next[selected]=n
                                if(next[selected]!=puzzle.solution[selected] && next[selected]!=0) errors++
                                cells=next
                                notes=notes-(selected)
                            }
                        }
                    }, contentPadding=PaddingValues(0.dp), modifier=Modifier.fillMaxHeight()) { Text(n.toString()) }
                }
            }
        }
        if(finished) Text("Ολοκληρώθηκε! Μπράβο!", color=Color(0xFF65D6A4), fontWeight=FontWeight.Bold)
        Button(onClick={startNew(difficulty)}, modifier=Modifier.fillMaxWidth()) { Text("Νέο παιχνίδι") }
    }
    if (showHelp) AlertDialog(
        onDismissRequest = { showHelp = false },
        title = { Text("Κανόνες Sudoku") },
        text = { Text("Συμπλήρωσε το πλέγμα 9×9 με αριθμούς 1–9. Κάθε γραμμή, στήλη και τετράγωνο 3×3 πρέπει να περιέχει κάθε αριθμό ακριβώς μία φορά. Τα αρχικά στοιχεία δεν αλλάζουν. Επίλεξε κελί και αριθμό· οι Σημειώσεις κρατούν προσωρινές υποψήφιες τιμές. Η Αναίρεση επαναφέρει την προηγούμενη κίνηση.") },
        confirmButton = { TextButton(onClick = { showHelp = false }) { Text("Κλείσιμο") } }
    )
}

private fun reversiLegal(board: List<Int>, player: Int): Set<Int> {
    val dirs=listOf(-1 to -1,-1 to 0,-1 to 1,0 to -1,0 to 1,1 to -1,1 to 0,1 to 1)
    return (0..63).filter { board[it]==0 && dirs.any { (dr,dc) ->
        val r=it/8+dr; val c=it%8+dc
        var rr=r; var cc=c; var seen=false
        while(rr in 0..7 && cc in 0..7 && board[rr*8+cc]==-player) { seen=true; rr+=dr; cc+=dc }
        seen && rr in 0..7 && cc in 0..7 && board[rr*8+cc]==player
    } }.toSet()
}
private val reversiWeights = intArrayOf(
    120,-20,20,5,5,20,-20,120,
    -20,-40,-5,-5,-5,-5,-40,-20,
    20,-5,15,3,3,15,-5,20,
    5,-5,3,3,3,3,-5,5,
    5,-5,3,3,3,3,-5,5,
    20,-5,15,3,3,15,-5,20,
    -20,-40,-5,-5,-5,-5,-40,-20,
    120,-20,20,5,5,20,-20,120
)
private fun reversiEvaluate(board: List<Int>, player: Int): Int {
    val other=-player
    val mine=board.count { it==player }; val theirs=board.count { it==other }
    val empty=64-mine-theirs
    val myMoves=reversiLegal(board,player).size
    val theirMoves=reversiLegal(board,other).size
    if(empty==0 || (myMoves==0 && theirMoves==0)) {
        val diff=mine-theirs
        return if(diff>0) 100000+diff else if(diff<0) -100000+diff else 0
    }
    var positional=0
    for(i in 0 until 64) {
        if(board[i]==player) positional+=reversiWeights[i]
        if(board[i]==other) positional-=reversiWeights[i]
    }
    return positional+(myMoves-theirMoves)*8+(mine-theirs)*(if(empty<15) 6 else 1)
}
private fun reversiMinimax(board: List<Int>, turn: Int, player: Int, depth: Int, alphaIn: Int, betaIn: Int): Int {
    if(depth<=0) return reversiEvaluate(board,player)
    val moves=reversiLegal(board,turn).sortedByDescending { reversiWeights[it] }
    if(moves.isEmpty()) {
        if(reversiLegal(board,-turn).isEmpty()) return reversiEvaluate(board,player)
        return reversiMinimax(board,-turn,player,depth-1,alphaIn,betaIn)
    }
    val maximizing=turn==player
    var alpha=alphaIn; var beta=betaIn
    var best=if(maximizing) Int.MIN_VALUE else Int.MAX_VALUE
    for(move in moves) {
        val score=reversiMinimax(reversiMove(board,move,turn),-turn,player,depth-1,alpha,beta)
        best=if(maximizing) maxOf(best,score) else minOf(best,score)
        if(maximizing) alpha=maxOf(alpha,best) else beta=minOf(beta,best)
        if(beta<=alpha) break
    }
    return best
}
private fun reversiChooseMove(board: List<Int>, player: Int, difficulty: String): Int? {
    val moves=reversiLegal(board,player).toList()
    if(moves.isEmpty()) return null
    if(difficulty=="Εύκολο") return moves.random()
    val depth=if(difficulty=="Δύσκολο") 4 else 2
    val scored=moves.map { move ->
        val next=reversiMove(board,move,player)
        val bonus=if(difficulty=="Κανονικό") (next.count { it==player }-board.count { it==player })*2 else 0
        move to (reversiMinimax(next,-player,player,depth-1,Int.MIN_VALUE,Int.MAX_VALUE)+bonus)
    }
    val best=scored.maxOf { it.second }
    return scored.filter { it.second>=best-(if(difficulty=="Κανονικό") 6 else 0) }.random().first
}

private fun reversiMove(board: List<Int>, at: Int, player: Int): List<Int> {
    if(at !in 0..63 || at !in reversiLegal(board,player)) return board
    val next=board.toMutableList(); next[at]=player
    for((dr,dc) in listOf(-1 to -1,-1 to 0,-1 to 1,0 to -1,0 to 1,1 to -1,1 to 0,1 to 1)) {
        var r=at/8+dr; var c=at%8+dc; val line=mutableListOf<Int>()
        while(r in 0..7 && c in 0..7 && next[r*8+c]==-player) { line.add(r*8+c);r+=dr;c+=dc }
        if(line.isNotEmpty() && r in 0..7 && c in 0..7 && next[r*8+c]==player) line.forEach { next[it]=player }
    }
    return next
}

@Composable
fun NativeReversiScreen(context: Context, onBack: () -> Unit) {
    val saved = remember { NativeGameStore.load(context, "reversi") }
    var showHelp by rememberSaveable { mutableStateOf(false) }
    val opening = List(64){0}.toMutableList().also { it[27]=-1;it[36]=-1;it[28]=1;it[35]=1 }
    var board by remember { mutableStateOf(saved?.optJSONArray("board")?.nativeSignedIntList(64, -1, 1) ?: opening) }
    var player by rememberSaveable { mutableIntStateOf(saved?.optInt("player", 1)?.takeIf { it == 1 || it == -1 } ?: 1) }
    var mode by rememberSaveable { mutableStateOf(saved?.optString("mode")?.takeIf { it in setOf("Υπολογιστής", "2 παίκτες") } ?: "Υπολογιστής") }
    var difficulty by rememberSaveable { mutableStateOf(saved?.optString("difficulty")?.takeIf { it in setOf("Εύκολο", "Κανονικό", "Δύσκολο") } ?: "Κανονικό") }
    var history by remember {
        mutableStateOf(buildList {
            val rows = saved?.optJSONArray("history") ?: JSONArray()
            for (i in 0 until rows.length()) {
                val row = rows.optJSONObject(i) ?: continue
                val prior = row.optJSONArray("board")?.nativeSignedIntList(64, -1, 1) ?: continue
                val priorPlayer = row.optInt("player", 0)
                if (priorPlayer == 1 || priorPlayer == -1) add(prior to priorPlayer)
            }
        })
    }
    var paused by rememberSaveable { mutableStateOf(saved?.optBoolean("paused", true) ?: true) }
    var hint by rememberSaveable { mutableStateOf(saved?.optBoolean("hint", true) ?: true) }
    var seconds by rememberSaveable { mutableIntStateOf(saved?.optInt("seconds", 0)?.coerceAtLeast(0) ?: 0) }
    var resultRecorded by rememberSaveable { mutableStateOf(saved?.optBoolean("resultRecorded", false) ?: false) }
    var cpuWins by remember { mutableIntStateOf(context.getSharedPreferences("native_reversi_stats", Context.MODE_PRIVATE).getInt("cpu_wins", 0)) }
    var cpuLosses by remember { mutableIntStateOf(context.getSharedPreferences("native_reversi_stats", Context.MODE_PRIVATE).getInt("cpu_losses", 0)) }
    var cpuDraws by remember { mutableIntStateOf(context.getSharedPreferences("native_reversi_stats", Context.MODE_PRIVATE).getInt("cpu_draws", 0)) }
    var blackWins by remember { mutableIntStateOf(context.getSharedPreferences("native_reversi_stats", Context.MODE_PRIVATE).getInt("black_wins", 0)) }
    var whiteWins by remember { mutableIntStateOf(context.getSharedPreferences("native_reversi_stats", Context.MODE_PRIVATE).getInt("white_wins", 0)) }
    var localDraws by remember { mutableIntStateOf(context.getSharedPreferences("native_reversi_stats", Context.MODE_PRIVATE).getInt("local_draws", 0)) }
    val legal=reversiLegal(board,player)
    val black=board.count{it==1}; val white=board.count{it==-1}
    val over=legal.isEmpty() && reversiLegal(board,-player).isEmpty()
    fun apply(at:Int) {
        if(at !in legal || paused || over) return
        history=history+listOf(board.toList() to player)
        board=reversiMove(board,at,player)
        player= -player
        if(reversiLegal(board,player).isEmpty() && reversiLegal(board,-player).isNotEmpty()) player= -player
    }
    LaunchedEffect(board,player,mode,difficulty,paused,over) {
        if(mode=="Υπολογιστής" && player==-1 && !paused && !over) {
            delay(450)
            val chosen=reversiChooseMove(board,-1,difficulty)
            if(chosen!=null) board=reversiMove(board,chosen,-1)
            player=if(reversiLegal(board,1).isEmpty() && reversiLegal(board,-1).isNotEmpty()) -1 else 1
        }
    }
    LaunchedEffect(board, player, mode, difficulty, hint, seconds, resultRecorded, history, paused) {
        val historyJson = JSONArray()
        history.forEach { (prior, priorPlayer) ->
            historyJson.put(JSONObject().put("board", JSONArray(prior)).put("player", priorPlayer))
        }
        NativeGameStore.save(context, "reversi", JSONObject()
            .put("board", JSONArray(board))
            .put("player", player)
            .put("mode", mode)
            .put("difficulty", difficulty)
            .put("paused", paused)
            .put("hint", hint)
            .put("seconds", seconds)
            .put("resultRecorded", resultRecorded)
            .put("history", historyJson))
    }
    LaunchedEffect(paused,over) {
        while(!paused && !over) { delay(1000); seconds++ }
    }
    LaunchedEffect(over) {
        if(over && !resultRecorded) {
            val prefs=context.getSharedPreferences("native_reversi_stats",Context.MODE_PRIVATE)
            val field=if(mode=="Υπολογιστής") when { black>white->"cpu_wins";white>black->"cpu_losses";else->"cpu_draws" } else when { black>white->"black_wins";white>black->"white_wins";else->"local_draws" }
            val total = prefs.getInt(field,0)+1
            prefs.edit().putInt(field,total).apply()
            when(field) {
                "cpu_wins" -> cpuWins = total
                "cpu_losses" -> cpuLosses = total
                "cpu_draws" -> cpuDraws = total
                "black_wins" -> blackWins = total
                "white_wins" -> whiteWins = total
                "local_draws" -> localDraws = total
            }
            resultRecorded=true
        }
    }
    Column(Modifier.fillMaxSize().background(GameBg).padding(12.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick=onBack){Text("‹ Εφαρμογές")}
            Text("Reversi",color=GameText,fontSize=22.sp,fontWeight=FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick={showHelp=true}){Text("?")}
                TextButton(onClick={paused=!paused}){Text(if(paused) "▶" else "Ⅱ")}
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Text("● $black",color=GameText,fontWeight=FontWeight.Bold)
            Text("○ $white",color=GameText,fontWeight=FontWeight.Bold)
            Text("${seconds/60}:${(seconds%60).toString().padStart(2,'0')}",color=GameText)
        }
        Card(colors = CardDefaults.cardColors(containerColor = GameCard)) {
            Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (mode == "Υπολογιστής") {
                    Text("Υπολογιστής · Νίκες $cpuWins · Ήττες $cpuLosses · Ισοπαλίες $cpuDraws", color = GameText, fontSize = 10.sp)
                } else {
                    Text("Δύο παίκτες · Μαύρα $blackWins · Λευκά $whiteWins · Ισοπαλίες $localDraws", color = GameText, fontSize = 10.sp)
                }
            }
        }

        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            FilterChip(selected=mode=="Υπολογιστής",onClick={mode="Υπολογιστής";player=1},label={Text("Υπολογιστής")})
            FilterChip(selected=mode=="2 παίκτες",onClick={mode="2 παίκτες";player=1},label={Text("2 παίκτες")})
            FilterChip(selected=hint,onClick={hint=!hint},label={Text("Υπόδειξη")})
        }
        if(mode=="Υπολογιστής") Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            listOf("Εύκολο","Κανονικό","Δύσκολο").forEach { level->FilterChip(selected=difficulty==level,onClick={difficulty=level},label={Text(level)}) }
        }
        if(paused) Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){Text("Παύση",color=GameText)}
        else Column(Modifier.fillMaxWidth().aspectRatio(1f).background(Color(0xFF176B4B),RoundedCornerShape(8.dp)).padding(3.dp)) {
            for(r in 0..7) Row(Modifier.weight(1f)) {
                for(c in 0..7) {
                    val at=r*8+c; val v=board[at]
                    Box(Modifier.weight(1f).fillMaxHeight().padding(1.dp).background(Color(0xFF24845D)).clickable { apply(at) },contentAlignment=Alignment.Center) {
                        if(v!=0) Box(Modifier.fillMaxSize(.78f).background(if(v==1) Color(0xFF101820) else Color.White, RoundedCornerShape(50)))
                        else if(at in legal && hint) Box(Modifier.size(8.dp).background(Color(0xFFFFD166),RoundedCornerShape(50)))
                    }
                }
            }
        }
        Text(if(over) when {black>white->"Νίκη μαύρων";white>black->"Νίκη λευκών";else->"Ισοπαλία"} else "Σειρά: ${if(player==1) "Μαύρα" else "Λευκά"}",color=if(over) Color(0xFF65D6A4) else GameText,fontWeight=FontWeight.Bold)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            TextButton(onClick={if(history.isNotEmpty()){val previous=history.last();board=previous.first;player=previous.second;history=history.dropLast(1);resultRecorded=false}}){Text("↶ Αναίρεση")}
            Button(onClick={board=List(64){0}.toMutableList().also{it[27]=-1;it[36]=-1;it[28]=1;it[35]=1};player=1;history=emptyList();paused=false;seconds=0;resultRecorded=false}){Text("Νέο παιχνίδι")}
        }
    }
    if (showHelp) AlertDialog(
        onDismissRequest = { showHelp = false },
        title = { Text("Κανόνες Reversi") },
        text = { Text("Παίζουν εναλλάξ τα μαύρα και τα λευκά. Τοποθέτησε δίσκο σε κενό τετράγωνο ώστε να περικλείσεις έναν ή περισσότερους αντίπαλους δίσκους σε ευθεία γραμμή· οι περικλεισμένοι δίσκοι αλλάζουν χρώμα. Αν δεν υπάρχει νόμιμη κίνηση, η σειρά περνά στον αντίπαλο. Η παρτίδα τελειώνει όταν κανείς δεν μπορεί να παίξει και κερδίζει το χρώμα με τους περισσότερους δίσκους. Η Υπόδειξη επισημαίνει νόμιμες κινήσεις.") },
        confirmButton = { TextButton(onClick = { showHelp = false }) { Text("Κλείσιμο") } }
    )
}
