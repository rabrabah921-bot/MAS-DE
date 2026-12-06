package com.masroufi.app

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.*

data class Tx(val id: Long, val income: Boolean, val amount: Double, val category: String, val note: String, val time: Long)

class VM(app: Application) : AndroidViewModel(app) {
    private val p = app.getSharedPreferences("db", 0)
    var list by mutableStateOf(load())
        private set
    private fun load(): List<Tx> {
        val a = JSONArray(p.getString("tx", "[]"))
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Tx(o.getLong("id"), o.getBoolean("i"), o.getDouble("a"), o.getString("c"), o.getString("n"), o.getLong("t"))
        }
    }
    private fun save() {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("id", it.id).put("i", it.income).put("a", it.amount).put("c", it.category).put("n", it.note).put("t", it.time)) }
        p.edit().putString("tx", a.toString()).apply()
    }
    fun add(t: Tx) { list = (list + t).sortedByDescending { it.time }; save() }
    fun del(t: Tx) { list = list - t; save() }
}

val Green = Color(0xFF2E9E6B); val Red = Color(0xFFE5484D); val Navy = Color(0xFF14213D)
fun money(v: Double) = String.format(Locale.US, "%,.2f دج", v)

fun monthTx(l: List<Tx>, offset: Int): List<Tx> {
    val c = Calendar.getInstance().apply { add(Calendar.MONTH, offset) }
    return l.filter { val d = Calendar.getInstance().apply { timeInMillis = it.time }
        d[Calendar.MONTH] == c[Calendar.MONTH] && d[Calendar.YEAR] == c[Calendar.YEAR] }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        setContent {
            MaterialTheme(colorScheme = lightColorScheme(primary = Navy, secondary = Green, background = Color(0xFFF5F7FA))) {
                App()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(vm: VM = viewModel()) {
    var tab by remember { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf<Boolean?>(null) }
    var fab by remember { mutableStateOf(false) }
    Scaffold(
        topBar = { TopAppBar(title = { Text(if (tab == 0) "نظرة عامة" else "المعاملات", fontWeight = FontWeight.Bold) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Navy, titleContentColor = Color.White)) },
        bottomBar = { NavigationBar {
            NavigationBarItem(tab == 0, { tab = 0 }, { Icon(Icons.Default.Dashboard, null) }, label = { Text("الرئيسية") })
            NavigationBarItem(tab == 1, { tab = 1 }, { Icon(Icons.Default.List, null) }, label = { Text("المعاملات") })
        } },
        floatingActionButton = { Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (fab) {
                ExtendedFloatingActionButton({ dialog = true; fab = false }, containerColor = Green, contentColor = Color.White) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(8.dp)); Text("دخل") }
                ExtendedFloatingActionButton({ dialog = false; fab = false }, containerColor = Red, contentColor = Color.White) { Icon(Icons.Default.Remove, null); Spacer(Modifier.width(8.dp)); Text("مصروف") }
            }
            FloatingActionButton({ fab = !fab }) { Icon(if (fab) Icons.Default.Close else Icons.Default.Add, null) }
        } },
        containerColor = MaterialTheme.colorScheme.background
    ) { pad ->
        Box(Modifier.padding(pad)) { if (tab == 0) Overview(vm) else History(vm) }
    }
    dialog?.let { inc -> AddDialog(inc, { dialog = null }) { vm.add(it); dialog = null } }
}

@Composable
fun CardBox(title: String, content: @Composable ColumnScope.() -> Unit) = Card(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), RoundedCornerShape(20.dp),
    CardDefaults.cardColors(Color.White), CardDefaults.cardElevation(2.dp)) {
    Column(Modifier.padding(16.dp)) { Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp); Spacer(Modifier.height(10.dp)); content() }
}

@Composable
fun Overview(vm: VM) {
    val all = vm.list
    val balance = all.sumOf { if (it.income) it.amount else -it.amount }
    LazyColumn(contentPadding = PaddingValues(bottom = 150.dp)) {
        item { CardBox("الرصيد المتاح") {
            Text(money(balance), fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = if (balance >= 0) Green else Red) } }
        item { CardBox("ملخص الشهر") { Row {
            listOf("هذا الشهر" to 0, "الشهر الماضي" to -1).forEach { (n, o) ->
                val m = monthTx(all, o); val i = m.filter { it.income }.sumOf { it.amount }; val e = m.filter { !it.income }.sumOf { it.amount }
                Column(Modifier.weight(1f)) { Text(n, color = Color.Gray); Text("+ ${money(i)}", color = Green, fontSize = 13.sp)
                    Text("- ${money(e)}", color = Red, fontSize = 13.sp); Text(money(i - e), fontWeight = FontWeight.Bold) }
            } } } }
        item { CardBox("المصاريف - آخر 7 أيام") { Chart(all) } }
    }
}

@Composable
fun Chart(all: List<Tx>) {
    val days = (6 downTo 0).map { d -> val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -d) }
        c to all.filter { !it.income && Calendar.getInstance().apply { timeInMillis = it.time }.let { x -> x[Calendar.DAY_OF_YEAR] == c[Calendar.DAY_OF_YEAR] && x[Calendar.YEAR] == c[Calendar.YEAR] } }.sumOf { it.amount } }
    val max = (days.maxOf { it.second }).coerceAtLeast(1.0)
    if (days.all { it.second == 0.0 }) { Text("لا توجد معاملات", color = Color.Gray); return }
    Canvas(Modifier.fillMaxWidth().height(140.dp)) {
        val w = size.width / 7
        days.forEachIndexed { i, (_, v) -> val h = (v / max * size.height).toFloat()
            drawRoundRect(Red, Offset(i * w + w * .2f, size.height - h), Size(w * .6f, h), CornerRadius(8f, 8f)) }
    }
}

@Composable
fun History(vm: VM) {
    if (vm.list.isEmpty()) { Box(Modifier.fillMaxSize(), Alignment.Center) { Text("لا توجد معاملات بعد", color = Color.Gray) }; return }
    val f = remember { SimpleDateFormat("dd/MM/yyyy", Locale.US) }
    LazyColumn(contentPadding = PaddingValues(bottom = 150.dp)) {
        items(vm.list, key = { it.id }) { t ->
            ListItem(
                headlineContent = { Text(t.category, fontWeight = FontWeight.SemiBold) },
                supportingContent = { Text("${f.format(Date(t.time))}  ${t.note}") },
                trailingContent = { Row(verticalAlignment = Alignment.CenterVertically) {
                    Text((if (t.income) "+" else "-") + money(t.amount), color = if (t.income) Green else Red, fontWeight = FontWeight.Bold)
                    IconButton({ vm.del(t) }) { Icon(Icons.Default.Delete, null, tint = Color.Gray) } } })
            HorizontalDivider()
        }
    }
}

@Composable
fun AddDialog(income: Boolean, dismiss: () -> Unit, onSave: (Tx) -> Unit) {
    val cats = if (income) listOf("راتب", "عمل حر", "هدية", "أخرى") else listOf("طعام", "مواصلات", "فواتير", "تسوق", "صحة", "ترفيه", "أخرى")
    var amount by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }; var cat by remember { mutableStateOf(cats[0]) }
    AlertDialog(onDismissRequest = dismiss,
        title = { Text(if (income) "إضافة دخل" else "إضافة مصروف") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("المبلغ (دج)") }, singleLine = true)
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { cats.forEach { FilterChip(cat == it, { _ -> cat = it }, { Text(it) }) } }
            OutlinedTextField(note, { note = it }, label = { Text("ملاحظة") }, singleLine = true)
        } },
        confirmButton = { TextButton({ amount.toDoubleOrNull()?.takeIf { it > 0 }?.let { onSave(Tx(System.nanoTime(), income, it, cat, note, System.currentTimeMillis())) } }) { Text("حفظ") } },
        dismissButton = { TextButton(dismiss) { Text("إلغاء") } })
}
