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

private val GameBg = Color(0xFF071426)
private val GameCard = Color(0xFF123456)
private val GameBlue = Color(0xFF70BFFF)
private val GameText = Color(0xFFF2F8FF)
private val SudokuSolved = intArrayOf(
    1,2,3,4,5,6,7,8,9, 4,5,6,7,8,9,1,2,3, 7,8,9,1,2,3,4,5,6,
    2,3,4,5,6,7,8,9,1, 5,6,7,8,9,1,2,3,4, 8,9,1,2,3,4,5,6,7,
    3,4,5,6,7,8,9,1,2, 6,7,8,9,1,2,3,4,5, 9,1,2,3,4,5,6,7,8
)

@Composable
fun NativeSudokuScreen(context: Context, onBack: () -> Unit) {
    var puzzleNo by rememberSaveable { mutableIntStateOf(0) }
    var difficulty by rememberSaveable { mutableStateOf("Κανονικό") }
    var cells by remember { mutableStateOf(makeSudoku(puzzleNo, difficulty)) }
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    var notesMode by rememberSaveable { mutableStateOf(false) }
    var paused by rememberSaveable { mutableStateOf(false) }
    var seconds by rememberSaveable { mutableIntStateOf(0) }
    var errors by rememberSaveable { mutableIntStateOf(0) }
    var undo by remember { mutableStateOf(listOf<IntArray>()) }
    var notes by remember { mutableStateOf<Map<Int, Set<Int>>>(emptyMap()) }
    var finished by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(paused, finished) {
        while (!paused && !finished) { delay(1000); seconds++ }
    }

    val clues = remember(puzzleNo, difficulty) { makeSudoku(puzzleNo, difficulty).map { it > 0 } }
    val complete = cells.all { it > 0 } && cells.indices.all { i ->
        val r=i/9; val c=i%9; val v=cells[i]
        (0..8).count { cells[r*9+it]==v }==1 &&
            (0..8).count { cells[it*9+c]==v }==1 &&
            (0..8).count { cells[(r/3*3+it/3)*9+c/3*3+it%3]==v }==1
    }
    LaunchedEffect(complete) { if (complete) finished = true }

    Column(Modifier.fillMaxSize().background(GameBg).padding(12.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween, verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick=onBack) { Text("‹ Εφαρμογές") }
            Text("Sudoku", color=GameText, fontSize=22.sp, fontWeight=FontWeight.Bold)
            TextButton(onClick={paused=!paused}) { Text(if(paused) "▶" else "Ⅱ") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) {
            Text("Χρόνος: ${seconds/60}:${(seconds%60).toString().padStart(2,'0')}", color=GameText)
            Text("Λάθη: $errors", color=GameText)
        }
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            listOf("Εύκολο","Κανονικό","Δύσκολο").forEach { level ->
                FilterChip(selected=difficulty==level,onClick={difficulty=level;puzzleNo++;cells=makeSudoku(puzzleNo,level);selected=-1;seconds=0;errors=0;undo=emptyList();notes=emptyMap();finished=false},label={Text(level)})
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
                            Text(if(value==0) (notes[i]?.sorted()?.joinToString("") ?: "") else value.toString(), color=if(clues[i]) Color(0xFF132B42) else Color(0xFF1767A7), fontSize=if(value==0) 9.sp else 17.sp, fontWeight=if(clues[i]) FontWeight.Bold else FontWeight.Medium)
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
                                val updated=notes.toMutableMap()
                                val values=updated[selected].orEmpty().toMutableSet()
                                if (!values.add(n)) values.remove(n)
                                if (values.isEmpty()) updated.remove(selected) else updated[selected]=values
                                notes=updated
                            } else {
                                undo=undo+listOf(cells.toIntArray())
                                val next=cells.toMutableList()
                                next[selected]=n
                                if(next[selected]!=SudokuSolved[selected] && next[selected]!=0) errors++
                                cells=next
                                notes=notes-(selected)
                            }
                        }
                    }, contentPadding=PaddingValues(0.dp), modifier=Modifier.fillMaxHeight()) { Text(n.toString()) }
                }
            }
        }
        if(finished) Text("Ολοκληρώθηκε! Μπράβο!", color=Color(0xFF65D6A4), fontWeight=FontWeight.Bold)
        Button(onClick={puzzleNo++;cells=makeSudoku(puzzleNo,difficulty);selected=-1;seconds=0;errors=0;undo=emptyList();notes=emptyMap();finished=false}, modifier=Modifier.fillMaxWidth()) { Text("Νέο παιχνίδι") }
    }
}

private fun makeSudoku(seed: Int, difficulty: String): List<Int> {
    val shift=(seed%9+9)%9
    val remove=when(difficulty) { "Εύκολο"->32; "Δύσκολο"->52; else->42 }
    return SudokuSolved.mapIndexed { i,v ->
        val index=(i+shift*11)%81
        if ((index*37+seed*13)%81 < remove) 0 else v
    }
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
    var board by remember { mutableStateOf<List<Int>>(List(64){0}.toMutableList().also { it[27]=1;it[36]=1;it[28]=-1;it[35]=-1 }) }
    var player by rememberSaveable { mutableIntStateOf(1) }
    var mode by rememberSaveable { mutableStateOf("Υπολογιστής") }
    var difficulty by rememberSaveable { mutableStateOf("Κανονικό") }
    var history by remember { mutableStateOf(listOf<List<Int>>()) }
    var paused by rememberSaveable { mutableStateOf(false) }
    var hint by rememberSaveable { mutableStateOf(false) }
    val legal=reversiLegal(board,player)
    val black=board.count{it==1}; val white=board.count{it==-1}
    val over=legal.isEmpty() && reversiLegal(board,-player).isEmpty()
    fun apply(at:Int) {
        if(at !in legal || paused || over) return
        history=history+listOf(board.toList())
        board=reversiMove(board,at,player)
        player= -player
        if(reversiLegal(board,player).isEmpty() && reversiLegal(board,-player).isNotEmpty()) player= -player
    }
    LaunchedEffect(board,player,mode,paused,over) {
        if(mode=="Υπολογιστής" && player==-1 && !paused && !over) {
            delay(450)
            val moves=reversiLegal(board,-1)
            if(moves.isNotEmpty()) {
                val chosen=when(difficulty) {
                    "Εύκολο"->moves.first()
                    "Δύσκολο"->moves.maxByOrNull { at -> (if(at/8 in listOf(0,7)) 5 else 0)+(if(at%8 in listOf(0,7)) 5 else 0)+reversiMove(board,at,-1).count{it==-1} }!!
                    else->moves.maxByOrNull { at -> reversiMove(board,at,-1).count{it==-1} }!!
                }
                board=reversiMove(board,chosen,-1); player=1
            } else player=1
        }
    }
    Column(Modifier.fillMaxSize().background(GameBg).padding(12.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            TextButton(onClick=onBack){Text("‹ Εφαρμογές")}
            Text("Reversi",color=GameText,fontSize=22.sp,fontWeight=FontWeight.Bold)
            TextButton(onClick={paused=!paused}){Text(if(paused) "▶" else "Ⅱ")}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Text("● $black",color=GameText,fontWeight=FontWeight.Bold)
            Text("○ $white",color=GameText,fontWeight=FontWeight.Bold)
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
            TextButton(onClick={if(history.isNotEmpty()){board=history.last().toMutableList();history=history.dropLast(1);player= -player}}){Text("↶ Αναίρεση")}
            Button(onClick={board=List(64){0}.toMutableList().also{it[27]=1;it[36]=1;it[28]=-1;it[35]=-1};player=1;history=emptyList();paused=false}){Text("Νέο παιχνίδι")}
        }
    }
}
