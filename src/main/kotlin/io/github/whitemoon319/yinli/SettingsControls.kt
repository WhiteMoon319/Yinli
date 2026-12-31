package io.github.whitemoon319.yinli

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.maxLengthTrim
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ArrowRight
import top.yukonga.miuix.kmp.symbol.Symbol
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
internal fun SettingsActivity.buttons(confirm: String = "确定", accept: () -> Unit) {
    val current=remember(overlay) { currentAction() }
    Spacer(Modifier.height(18.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        TextButton("取消", { overlay=null }, Modifier.weight(1f))
        TextButton(confirm, { if (current()) { overlay=null; accept() } }, Modifier.weight(1f), colors=ButtonDefaults.textButtonColorsPrimary())
    }
}
internal fun SettingsActivity.dialog(title: String, content: String, action: (String) -> Unit) {
    overlay = {
        val field = rememberTextFieldState(initialText = content)
        WindowDialog(show=true, title=title, onDismissRequest={ overlay=null }) {
            Column {
                TextField(
                    state = field,
                    modifier = Modifier.fillMaxWidth(),
                    inputTransformation = InputTransformation.maxLengthTrim(200),
                    lineLimits = TextFieldLineLimits.SingleLine,
                )
                buttons { action(field.text.toString().trim()) }
            }
        }
    }
}
internal fun SettingsActivity.choice(label: String, labels: List<String>, action: (Int) -> Unit) {
    overlay = {
        val current=remember(overlay) { currentAction() }
        WindowDialog(show=true,title=label,onDismissRequest={ overlay=null }) {
            Column(Modifier.fillMaxWidth()) {
                Column(Modifier.heightIn(max=380.dp).overScrollVertical().verticalScroll(rememberScrollState())) {
                    labels.forEachIndexed { i,name ->
                        BasicComponent(title=name, insideMargin=PaddingValues(8.dp,14.dp), onClick={ if(current()) { overlay=null; action(i) } })
                    }
                }
                Spacer(Modifier.height(12.dp))
                TextButton("取消",{ overlay=null },Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
internal fun group(title: String, body: @Composable ColumnScope.() -> Unit) {
    if (title.isNotBlank()) Text(title,Modifier.padding(start=6.dp,top=20.dp,bottom=8.dp),
        color=MiuixTheme.colorScheme.onSurfaceVariantSummary,fontWeight=FontWeight.SemiBold,fontSize=14.sp)
    else Spacer(Modifier.height(12.dp))
    Card(modifier=Modifier.fillMaxWidth(), cornerRadius=YinliUi.cardRadius.dp, content=body)
}
@Composable
internal fun row(label:String, hint:String="", action:(()->Unit)?=null, end:(@Composable ()->Unit)?=null) {
    BasicComponent(title=label,summary=hint.ifBlank { null },onClick=action,endActions={
        if (end != null) end() else if (action!=null) arrow()
    })
}
@Composable
internal fun arrow() {
    Symbol(
        MiuixIcons.Symbol.ArrowRight,
        null,
        Modifier.size(22.dp),
        tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
    )
}

@Composable
internal fun SettingsActivity.glassPicker() {
    val presets = listOf("跟随主题" to null, "夜黑" to "#101114", "石墨" to "#252832",
        "雾蓝" to "#21374D", "松绿" to "#173C36", "暖白" to "#FAF6ED", "浅灰" to "#EDF0F5")
    val current = normalizeGlassColor(settings.txt("glassColor"))
    val name = presets.firstOrNull { it.second == current }?.first ?: "自定义"
    row("玻璃颜色", listOfNotNull(name,current).joinToString("  ·  ") + "  ·  底栏和迷你播放器", {
        choice("玻璃颜色", presets.map { (title,rgb) ->
            (if (rgb == current) "✓  " else "") + listOfNotNull(title,rgb).joinToString("     ")
        } + "自定义颜色…") { i ->
            if (i < presets.size) change("glassColor", presets[i].second)
            else dialog("输入六位颜色值，如 #16191D",current ?: "#16191D") { text ->
                val rgb = normalizeGlassColor(text)
                if (rgb == null) toast("请输入六位十六进制颜色值") else change("glassColor",rgb)
            }
        }
    }) {
        Box(Modifier.size(24.dp).background(settings.glassColor()?.let { Color(it) }
            ?: MiuixTheme.colorScheme.surfaceContainer, RoundedCornerShape(8.dp)))
        arrow()
    }
}
@Composable
internal fun SettingsActivity.toggle(k: String, name: String, hint: String = "") {
    val on = settings.enabled(k)
    row(name,hint,{change(k,!on)}) { Switch(checked=on,onCheckedChange={change(k,it)}) }
}
@Composable
internal fun SettingsActivity.number(k:String,name:String,initial:Int,range:IntRange,step:Int,unit:String="dp") {
    val n=settings.optInt(k,initial).coerceIn(range)
    var draft by remember(k,n) { mutableFloatStateOf(n.toFloat()) }
    BasicComponent(title=name,summary=if (k.startsWith("shift.")) "正数延后，负数提前" else null,
        onClick={dialog("$name  ${range.first} ~ ${range.last}","$n") { value -> value.toIntOrNull()?.let { change(k,it.coerceIn(range)) } ?: toast("请输入整数") }},
        endActions={
            if (k.startsWith("shift.")) IconButton(onClick={change(k,(n-step).coerceIn(range))}) { Text("−",fontSize=22.sp) }
            Text("${draft.toInt()} ${unit.substringBefore(' ')}", color=MiuixTheme.colorScheme.primary,fontWeight=FontWeight.Medium)
            if (k.startsWith("shift.")) IconButton(onClick={change(k,(n+step).coerceIn(range))}) { Text("+",fontSize=22.sp) }
        }, bottomAction={
            Slider(value=draft,onValueChange={ value ->
                draft=(range.first + kotlin.math.round((value-range.first)/step).toInt()*step).coerceIn(range).toFloat()
            }, valueRange=range.first.toFloat()..range.last.toFloat(),onValueChangeFinished={ if (draft.toInt()!=n) change(k,draft.toInt()) },modifier=Modifier.fillMaxWidth().padding(top=8.dp))
        })
}
@Composable
internal fun SettingsActivity.order(k:String,name:String,choices:List<String>,initial:String="") {
    val current=settings.order(k,initial)
    row(name,current.joinToString(" · ").ifBlank { "跟随 QQ 音乐" },{
        val all=(current+choices).distinct()
        overlay={
            val chosen=remember { mutableStateListOf<String>().also { it.addAll(current) } }
            WindowDialog(show=true,title=name,summary="按勾选顺序排列，清空后跟随默认设置",onDismissRequest={overlay=null}) {
                Column(Modifier.fillMaxWidth()) {
                    Column(Modifier.heightIn(max=360.dp).overScrollVertical().verticalScroll(rememberScrollState())) {
                        all.forEach { option ->
                            val n=chosen.indexOf(option)
                            BasicComponent(title=option,insideMargin=PaddingValues(6.dp,10.dp),onClick={ if(n>=0) chosen.remove(option) else chosen.add(option) },endActions={
                                if(n>=0) Text("${n+1}  ",color=MiuixTheme.colorScheme.primary)
                                Checkbox(state=if(n>=0) ToggleableState.On else ToggleableState.Off,onClick=null)
                            })
                        }
                    }
                    TextButton("恢复默认",{ overlay=null;change(k,null) },Modifier.fillMaxWidth().padding(top=10.dp))
                    buttons("保存") { change(k,chosen.joinToString(",").ifBlank { null }) }
                }
            }
        }
    })
}
