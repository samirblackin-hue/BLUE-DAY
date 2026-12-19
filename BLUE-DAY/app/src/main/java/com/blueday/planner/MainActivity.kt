package com.blueday.planner

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.geometry.Offset
import androidx.datastore.preferences.core.edit
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.*
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.ViewModelProvider
import com.blueday.planner.data.*
import com.blueday.planner.reminders.ReminderManager
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.*
import java.time.format.TextStyle
import java.util.Locale

private val Ice = Color(0xFFEAF7FF)
private val Blue = Color(0xFF278BFF)
private val Deep = Color(0xFF164A79)
private val Sky = Color(0xFFBFE8FF)
private val WhiteGlass = Color(0xDFFFFFFF)

class MainActivity : ComponentActivity() {
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ReminderManager.channels(this)
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent { BlueDayTheme { val vm: PlannerViewModel = viewModel(factory = PlannerViewModel.Companion.Factory(PlannerDatabase.get(applicationContext), applicationContext)); BlueDayApp(vm) } }
    }
}

class PlannerViewModel(private val db: PlannerDatabase, private val app: android.content.Context) : ViewModel() {
    private val dao = db.dao()
    var selectedDate by mutableStateOf(LocalDate.now()); private set
    var tasks by mutableStateOf<List<Task>>(emptyList()); private set
    var monthTasks by mutableStateOf<List<Task>>(emptyList()); private set
    var note by mutableStateOf(""); private set
    var showEditor by mutableStateOf(false)
    var editing by mutableStateOf<Task?>(null); private set
    var animations by mutableStateOf(true); private set
    private var tasksJob: Job? = null
    private var noteJob: Job? = null
    init {
        viewModelScope.launch { if (dao.categories().first().isEmpty()) { dao.addCategory(Category(name="Personal")); dao.addCategory(Category(name="Study", colorHex="#58B8FF")); dao.addCategory(Category(name="Work", colorHex="#7D9CFF")) } }
        tasksJob = viewModelScope.launch { dao.tasksForDate(selectedDate.toString()).collect { tasks = it } }
        viewModelScope.launch { dao.tasksBetween(LocalDate.now().withDayOfMonth(1).toString(), LocalDate.now().withDayOfMonth(1).plusMonths(1).minusDays(1).toString()).collect { monthTasks = it } }
        noteJob = viewModelScope.launch { dao.noteForDate(selectedDate.toString()).collect { note = it?.text ?: "" } }
        viewModelScope.launch { app.settingsStore.data.collect { animations = it[SettingsKeys.animations] ?: true } }
    }
    fun select(date: LocalDate) { selectedDate = date; tasksJob?.cancel(); noteJob?.cancel(); tasksJob = viewModelScope.launch { dao.tasksForDate(date.toString()).collect { tasks = it } }; noteJob = viewModelScope.launch { dao.noteForDate(date.toString()).collect { note = it?.text ?: "" } } }
    fun save(task: Task) { viewModelScope.launch { dao.saveTask(task); ReminderManager.schedule(app, task); showEditor = false; editing = null } }
    fun edit(task: Task?) { editing = task; showEditor = true }
    fun remove(task: Task) { viewModelScope.launch { dao.deleteTask(task); ReminderManager.cancel(app, task.id) } }
    fun toggle(task: Task) { viewModelScope.launch { dao.setDone(task.id, !task.isDone); ReminderManager.cancel(app, task.id) } }
    fun saveNote(text: String) { note = text; viewModelScope.launch { dao.saveNote(DailyNote(selectedDate.toString(), text)) } }
    fun updateAnimations(value: Boolean) { animations = value; viewModelScope.launch { app.settingsStore.edit { it[SettingsKeys.animations] = value } } }
    companion object { class Factory(private val db: PlannerDatabase, private val context: android.content.Context) : ViewModelProvider.Factory { @Suppress("UNCHECKED_CAST") override fun <T : ViewModel> create(modelClass: Class<T>): T = PlannerViewModel(db, context) as T } }
}

@Composable fun BlueDayTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = lightColorScheme(primary = Blue, onPrimary = Color.White, background = Ice, surface = Color.White, onSurface = Deep, secondary = Color(0xFF65C9FF)), content = content)
}

@Composable fun BlueDayApp(vm: PlannerViewModel) {
    var tab by remember { mutableStateOf(0) }
    Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFFDAF2FF), Ice, Color(0xFFC9E9FF))))) {
        BubbleBackdrop()
        Column(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("BLUE DAY", color = Deep, fontWeight = FontWeight.Black, letterSpacing = 2.sp, fontSize = 23.sp); Text("Make room for a lovely day.", color = Deep.copy(alpha=.62f), fontSize = 12.sp) }
                Surface(shape = CircleShape, color = Color.White.copy(alpha=.65f), shadowElevation = 8.dp) { Icon(Icons.Default.WbSunny, null, tint = Blue, modifier = Modifier.padding(12.dp).size(22.dp)) }
            }
            Spacer(Modifier.height(18.dp))
            AnimatedContent(tab, label="screen") { page -> when(page) { 0 -> CalendarScreen(vm); 1 -> ProgressScreen(vm); else -> SettingsScreen(vm) } }
            Spacer(Modifier.weight(1f))
            NavigationBar(containerColor = Color.White.copy(alpha=.78f), tonalElevation = 0.dp, modifier = Modifier.padding(bottom=10.dp).clip(RoundedCornerShape(26.dp))) {
                NavigationBarItem(selected=tab==0,onClick={tab=0},icon={Icon(Icons.Default.CalendarMonth,null)},label={Text("Planner")})
                NavigationBarItem(selected=tab==1,onClick={tab=1},icon={Icon(Icons.Default.AutoGraph,null)},label={Text("Progress")})
                NavigationBarItem(selected=tab==2,onClick={tab=2},icon={Icon(Icons.Default.Tune,null)},label={Text("Settings")})
            }
        }
        if (vm.showEditor) TaskEditor(vm, vm.editing)
    }
}

@Composable private fun BubbleBackdrop() {
    Canvas(Modifier.fillMaxSize()) { val circles = listOf(Offset(size.width*.9f,size.height*.12f) to 42f, Offset(size.width*.08f,size.height*.42f) to 25f, Offset(size.width*.8f,size.height*.73f) to 34f); circles.forEach { (p,r) -> drawCircle(Color.White.copy(alpha=.18f), r, p); drawCircle(Color.White.copy(alpha=.35f), r*.22f, Offset(p.x-r*.35f,p.y-r*.4f)) } }
}

@Composable private fun GlassCard(modifier: Modifier=Modifier, content: @Composable ColumnScope.()->Unit) {
    Surface(modifier=modifier, shape=RoundedCornerShape(26.dp), color=WhiteGlass, shadowElevation=8.dp, border=BorderStroke(1.dp, Color.White.copy(alpha=.9f))) { Column(Modifier.padding(15.dp), content=content) }
}

@Composable private fun CalendarScreen(vm: PlannerViewModel) {
    var month by remember { mutableStateOf(YearMonth.now()) }
    val selected = vm.selectedDate
    val firstOffset = (month.atDay(1).dayOfWeek.value % 7)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text("Your calendar", color=Deep, fontSize=19.sp, fontWeight=FontWeight.Bold); Text(month.month.getDisplayName(TextStyle.FULL, Locale.getDefault())+" ${month.year}", color=Blue, fontSize=13.sp) }
                IconButton(onClick={month=month.minusMonths(1)}) { Icon(Icons.Default.ChevronLeft,null,tint=Deep) }
                IconButton(onClick={month=month.plusMonths(1)}) { Icon(Icons.Default.ChevronRight,null,tint=Deep) }
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement=Arrangement.SpaceBetween) { listOf("S","M","T","W","T","F","S").forEach { Text(it, Modifier.weight(1f), color=Deep.copy(alpha=.55f), textAlign=androidx.compose.ui.text.style.TextAlign.Center, fontWeight=FontWeight.SemiBold) } }
            Spacer(Modifier.height(7.dp))
            for (week in 0..5) Row(Modifier.fillMaxWidth()) { for (day in 0..6) {
                val n=week*7+day-firstOffset+1; val valid=n in 1..month.lengthOfMonth(); val date=if(valid) month.atDay(n) else null
                val hasTasks=date!=null && vm.monthTasks.any { it.date==date.toString() }
                val isSelected=date==selected
                Box(Modifier.weight(1f).padding(2.dp).aspectRatio(1f).clip(CircleShape).background(if(isSelected) Brush.linearGradient(listOf(Blue,Color(0xFF72C8FF))) else Brush.linearGradient(listOf(Color.White.copy(alpha=.62f),Color.White.copy(alpha=.2f)))).clickable(enabled=valid){vm.select(date!!)}, contentAlignment=Alignment.Center) {
                    if(valid) Column(horizontalAlignment=Alignment.CenterHorizontally, verticalArrangement=Arrangement.Center) { Text("$n", color=if(isSelected) Color.White else Deep, fontWeight=if(isSelected) FontWeight.Bold else FontWeight.Medium); if(hasTasks) Box(Modifier.size(4.dp).clip(CircleShape).background(if(isSelected) Color.White else Blue)) }
                }
            } }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text(selected.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMM")), color=Deep, fontSize=18.sp, fontWeight=FontWeight.Bold); Text("A little plan goes a long way", color=Deep.copy(alpha=.6f), fontSize=12.sp) }; FilledTonalButton(onClick={vm.edit(null)}, shape=RoundedCornerShape(18.dp)) { Icon(Icons.Default.Add,null); Spacer(Modifier.width(4.dp)); Text("Add task") } }
        Spacer(Modifier.height(10.dp))
        val done=vm.tasks.count{it.isDone}; val progress=if(vm.tasks.isEmpty())0f else done.toFloat()/vm.tasks.size
        GlassCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment=Alignment.CenterVertically) { Box(contentAlignment=Alignment.Center,modifier=Modifier.size(58.dp)) { CircularProgressIndicator(progress={progress}, modifier=Modifier.fillMaxSize(), color=Blue, trackColor=Sky, strokeWidth=6.dp); Text("${(progress*100).toInt()}%",fontSize=12.sp,fontWeight=FontWeight.Bold,color=Deep) }; Spacer(Modifier.width(12.dp)); Column { Text("Daily progress",fontWeight=FontWeight.Bold,color=Deep); Text("$done of ${vm.tasks.size} tasks completed",fontSize=12.sp,color=Deep.copy(alpha=.6f)) } }
        }
        Spacer(Modifier.height(10.dp))
        if(vm.tasks.isEmpty()) GlassCard(Modifier.fillMaxWidth()) { Text("Your day is a blank canvas ✨",color=Deep,fontWeight=FontWeight.SemiBold); Text("Add your first task and make today count.",color=Deep.copy(alpha=.6f),fontSize=12.sp) }
        else vm.tasks.forEach { task -> TaskRow(task, {vm.toggle(task)}, {vm.edit(task)}, {vm.remove(task)}) }
        Spacer(Modifier.height(10.dp))
        var dailyNote by remember(vm.selectedDate) { mutableStateOf(vm.note) }
        GlassCard(Modifier.fillMaxWidth()) { Text("Daily note",color=Deep,fontWeight=FontWeight.Bold); OutlinedTextField(value=dailyNote,onValueChange={dailyNote=it;vm.saveNote(it)},modifier=Modifier.fillMaxWidth(),placeholder={Text("A thought, intention, or little reminder…")},shape=RoundedCornerShape(18.dp),minLines=2,colors=OutlinedTextFieldDefaults.colors(unfocusedContainerColor=Color.White.copy(alpha=.5f),focusedContainerColor=Color.White.copy(alpha=.7f))) }
    }
}

@Composable private fun TaskRow(task: Task, toggle:()->Unit, edit:()->Unit, delete:()->Unit) {
    GlassCard(Modifier.fillMaxWidth().padding(bottom=7.dp)) { Row(verticalAlignment=Alignment.CenterVertically) { Checkbox(task.isDone,onCheckedChange={toggle()},colors=CheckboxDefaults.colors(checkedColor=Blue)); Column(Modifier.weight(1f).clickable{edit()}) { Text(task.title,color=Deep,fontWeight=FontWeight.SemiBold,textDecoration=if(task.isDone) TextDecoration.LineThrough else TextDecoration.None); Text("${task.startTime} · ${task.durationMinutes} min${if(task.reminder) " · reminder" else ""}",color=Deep.copy(alpha=.58f),fontSize=11.sp) }; IconButton(onClick=edit){Icon(Icons.Default.Edit,null,tint=Blue)}; IconButton(onClick=delete){Icon(Icons.Default.DeleteOutline,null,tint=Deep.copy(alpha=.5f))} } }
}

@Composable private fun TaskEditor(vm: PlannerViewModel, existing: Task?) {
    var title by remember(existing) { mutableStateOf(existing?.title ?: "") }; var details by remember(existing) { mutableStateOf(existing?.details ?: "") }; var time by remember(existing) { mutableStateOf(existing?.startTime ?: "09:00") }; var duration by remember(existing) { mutableStateOf((existing?.durationMinutes ?: 30).toString()) }; var reminder by remember(existing) { mutableStateOf(existing?.reminder ?: true) }; var repeat by remember(existing) { mutableStateOf(existing?.repeatRule ?: "NONE") }
    Box(Modifier.fillMaxSize().background(Color(0x660A3154)),contentAlignment=Alignment.Center) {
        Column(Modifier.fillMaxWidth().padding(20.dp).clip(RoundedCornerShape(30.dp)).background(Brush.linearGradient(listOf(Color.White,Color(0xFFE8F7FF)))).padding(20.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment=Alignment.CenterVertically){Text(if(existing==null)"Create a task" else "Edit task",Modifier.weight(1f),fontSize=20.sp,color=Deep,fontWeight=FontWeight.Bold);IconButton(onClick={vm.showEditor=false}){Icon(Icons.Default.Close,null,tint=Deep)}}
            OutlinedTextField(title,{title=it},modifier=Modifier.fillMaxWidth(),label={Text("What needs doing?")},shape=RoundedCornerShape(16.dp),singleLine=true)
            Spacer(Modifier.height(8.dp)); OutlinedTextField(details,{details=it},modifier=Modifier.fillMaxWidth(),label={Text("Details (optional)")},shape=RoundedCornerShape(16.dp),minLines=2)
            Spacer(Modifier.height(8.dp)); Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) { OutlinedTextField(time,{time=it},modifier=Modifier.weight(1f),label={Text("Time (HH:mm)")},shape=RoundedCornerShape(16.dp),singleLine=true); OutlinedTextField(duration,{duration=it.filter(Char::isDigit)},modifier=Modifier.weight(1f),label={Text("Minutes")},shape=RoundedCornerShape(16.dp),singleLine=true) }
            Row(verticalAlignment=Alignment.CenterVertically){Text("Reminder",Modifier.weight(1f),color=Deep);Switch(reminder,{reminder=it})}
            Text("Repeat",color=Deep,fontWeight=FontWeight.SemiBold); Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) { listOf("NONE","DAILY","WEEKLY").forEach { FilterChip(selected=repeat==it,onClick={repeat=it},label={Text(it.lowercase().replaceFirstChar(Char::uppercase))}) } }
            Spacer(Modifier.height(12.dp)); Button(onClick={ if(title.isNotBlank() && runCatching{LocalTime.parse(time)}.isSuccess) vm.save((existing ?: Task(title=title,date=vm.selectedDate.toString())).copy(title=title.trim(),details=details,startTime=time,durationMinutes=duration.toIntOrNull()?.coerceIn(5,1440)?:30,reminder=reminder,repeatRule=repeat,date=vm.selectedDate.toString())) },modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(18.dp),enabled=title.isNotBlank()){Text("Save task")}
        }
    }
}

@Composable private fun ProgressScreen(vm: PlannerViewModel) {
    val total=vm.tasks.size; val done=vm.tasks.count{it.isDone}; val pct=if(total==0)0 else done*100/total
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) { Text("Your progress",fontSize=22.sp,fontWeight=FontWeight.Bold,color=Deep); Text("Small steps add up.",color=Deep.copy(alpha=.6f)); Spacer(Modifier.height(16.dp)); GlassCard(Modifier.fillMaxWidth()) { Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){CircularProgressIndicator(progress={pct/100f},modifier=Modifier.size(150.dp),strokeWidth=12.dp,color=Blue,trackColor=Sky); Column(horizontalAlignment=Alignment.CenterHorizontally){Text("$pct%",fontSize=30.sp,fontWeight=FontWeight.Bold,color=Deep);Text("complete",color=Deep.copy(alpha=.6f),fontSize=12.sp)}}; Spacer(Modifier.height(15.dp)); Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly){Stat("Planned", "$total");Stat("Done","$done");Stat("Left","${total-done}")} }; Spacer(Modifier.height(12.dp)); GlassCard(Modifier.fillMaxWidth()){Text("A gentle reminder",fontWeight=FontWeight.Bold,color=Deep);Text("Progress isn't about perfect days. It's about returning to what matters, one task at a time.",color=Deep.copy(alpha=.7f),fontSize=13.sp)} }
}
@Composable private fun Stat(label:String,value:String){Column(horizontalAlignment=Alignment.CenterHorizontally){Text(value,fontSize=23.sp,fontWeight=FontWeight.Bold,color=Blue);Text(label,fontSize=11.sp,color=Deep.copy(alpha=.6f))}}

@Composable private fun SettingsScreen(vm: PlannerViewModel) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) { Text("Settings",fontSize=22.sp,fontWeight=FontWeight.Bold,color=Deep); Text("Make BLUE DAY feel like yours.",color=Deep.copy(alpha=.6f)); Spacer(Modifier.height(16.dp)); GlassCard(Modifier.fillMaxWidth()){Row(verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("Bubbly animations",fontWeight=FontWeight.SemiBold,color=Deep);Text("Use gentle motion throughout the app",fontSize=11.sp,color=Deep.copy(alpha=.6f))};Switch(vm.animations,{vm.updateAnimations(it)})}}; Spacer(Modifier.height(10.dp)); GlassCard(Modifier.fillMaxWidth()){Text("Notifications",fontWeight=FontWeight.Bold,color=Deep);Text("Task reminders appear at the time you choose. Android may delay alarms to protect battery, and exact timing depends on system permission.",fontSize=12.sp,color=Deep.copy(alpha=.65f));Spacer(Modifier.height(8.dp));Text("Tip: enable notifications for BLUE DAY in Android Settings if reminders don't appear.",fontSize=12.sp,color=Blue)}; Spacer(Modifier.height(10.dp)); GlassCard(Modifier.fillMaxWidth()){Text("About BLUE DAY",fontWeight=FontWeight.Bold,color=Deep);Text("A calm little space to plan your days, keep promises to yourself, and notice your progress.",fontSize=12.sp,color=Deep.copy(alpha=.65f));Text("Version 1.0.0",fontSize=11.sp,color=Blue)} }
}
