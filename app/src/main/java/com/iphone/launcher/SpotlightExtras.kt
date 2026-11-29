package com.iphone.launcher

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

// ---------------------------------------------------------------
// SPOTLIGHT EXTRAS: calculator, unit convert, contacts
// "12*(3+4)", "sqrt(144)", "5 km to miles", "72 f to c", naam likho to contact
// ---------------------------------------------------------------
private class MathParser(private val s: String) {
    private var i = 0

    fun parse(): Double? {
        return try {
            val v = expr()
            skip()
            if (i != s.length) null else v
        } catch (e: Exception) {
            null
        }
    }

    private fun skip() {
        while (i < s.length && s[i] == ' ') i++
    }

    private fun peek(): Char = if (i < s.length) s[i] else '\u0000'

    private fun expr(): Double {
        var v = term()
        while (true) {
            skip()
            val c = peek()
            if (c == '+') {
                i++
                v += term()
            } else if (c == '-') {
                i++
                v -= term()
            } else {
                break
            }
        }
        return v
    }

    private fun term(): Double {
        var v = power()
        while (true) {
            skip()
            val c = peek()
            if (c == '*' || c == 'x') {
                i++
                v *= power()
            } else if (c == '/') {
                i++
                v /= power()
            } else {
                break
            }
        }
        return v
    }

    private fun power(): Double {
        val b = unary()
        skip()
        if (peek() == '^') {
            i++
            return Math.pow(b, power())
        }
        return b
    }

    private fun unary(): Double {
        skip()
        val c = peek()
        if (c == '-') {
            i++
            return -unary()
        }
        if (c == '+') {
            i++
            return unary()
        }
        var v = atom()
        skip()
        while (peek() == '%') {
            i++
            v /= 100.0
            skip()
        }
        return v
    }

    private fun atom(): Double {
        skip()
        val c = peek()
        if (c == '(') {
            i++
            val v = expr()
            skip()
            if (peek() != ')') throw IllegalStateException()
            i++
            return v
        }
        if (c.isDigit() || c == '.') {
            val st = i
            while (i < s.length && (s[i].isDigit() || s[i] == '.')) i++
            return s.substring(st, i).toDouble()
        }
        if (c.isLetter()) {
            val st = i
            while (i < s.length && s[i].isLetter()) i++
            val name = s.substring(st, i)
            if (name == "pi") return Math.PI
            if (name == "e") return Math.E
            skip()
            if (peek() != '(') throw IllegalStateException()
            i++
            val a = expr()
            skip()
            if (peek() != ')') throw IllegalStateException()
            i++
            return when (name) {
                "sqrt" -> Math.sqrt(a)
                "sin" -> Math.sin(Math.toRadians(a))
                "cos" -> Math.cos(Math.toRadians(a))
                "tan" -> Math.tan(Math.toRadians(a))
                "log" -> Math.log10(a)
                "ln" -> Math.log(a)
                "abs" -> Math.abs(a)
                else -> throw IllegalStateException()
            }
        }
        throw IllegalStateException()
    }
}

fun formatNumber(v: Double): String {
    if (v.isNaN() || v.isInfinite()) return "?"
    if (v == floor(v) && abs(v) < 1e15) return v.toLong().toString()
    var t = String.format(Locale.US, "%.6f", v)
    t = t.trimEnd('0').trimEnd('.')
    return t
}

fun evalMath(raw: String): String? {
    val q = raw.lowercase(Locale.US).replace("\u00D7", "*").replace("\u00F7", "/").replace(" ", "")
    if (q.isEmpty() || q.length > 60) return null
    if (!q.any { it.isDigit() }) return null
    val looksPlain = q.all { it.isDigit() || it == '.' || it == '-' }
    if (looksPlain) return null
    val hasOp = q.any { it == '+' || it == '-' || it == '*' || it == '/' || it == '^' || it == '%' || it == '(' } ||
        q.contains("pi")
    if (!hasOp && !q.contains("x")) return null
    val v = MathParser(q).parse() ?: return null
    if (v.isNaN() || v.isInfinite()) return null
    return formatNumber(v)
}

// unit -> (category, base ke hisaab se factor)
private val UNITS: Map<String, Pair<String, Double>> = buildMap {
    fun add(cat: String, f: Double, vararg names: String) {
        for (n in names) put(n, Pair(cat, f))
    }
    add("len", 1.0, "m", "meter", "meters", "metre", "metres")
    add("len", 1000.0, "km", "kilometer", "kilometers", "kilometre", "kilometres")
    add("len", 0.01, "cm", "centimeter", "centimeters")
    add("len", 0.001, "mm", "millimeter", "millimeters")
    add("len", 1609.344, "mi", "mile", "miles")
    add("len", 0.3048, "ft", "foot", "feet")
    add("len", 0.0254, "inch", "inches", "in")
    add("len", 0.9144, "yd", "yard", "yards")
    add("mass", 1.0, "kg", "kilo", "kilos", "kilogram", "kilograms")
    add("mass", 0.001, "g", "gram", "grams")
    add("mass", 0.000001, "mg")
    add("mass", 0.45359237, "lb", "lbs", "pound", "pounds")
    add("mass", 0.0283495, "oz", "ounce", "ounces")
    add("mass", 1000.0, "ton", "tons", "tonne", "tonnes")
    add("vol", 1.0, "l", "liter", "liters", "litre", "litres")
    add("vol", 0.001, "ml", "milliliter", "milliliters")
    add("vol", 3.78541, "gal", "gallon", "gallons")
    add("vol", 0.236588, "cup", "cups")
    add("speed", 1.0, "m/s", "mps")
    add("speed", 0.277778, "kmh", "km/h", "kph")
    add("speed", 0.44704, "mph")
    add("speed", 0.514444, "knot", "knots")
    add("data", 1.0, "byte", "bytes")
    add("data", 1024.0, "kb")
    add("data", 1048576.0, "mb")
    add("data", 1073741824.0, "gb")
    add("data", 1099511627776.0, "tb")
    add("time", 1.0, "s", "sec", "second", "seconds")
    add("time", 60.0, "min", "minute", "minutes")
    add("time", 3600.0, "h", "hr", "hour", "hours")
    add("time", 86400.0, "day", "days")
    add("time", 604800.0, "week", "weeks")
    add("area", 1.0, "sqm", "m2")
    add("area", 0.092903, "sqft", "ft2")
    add("area", 4046.86, "acre", "acres")
    add("area", 10000.0, "hectare", "hectares", "ha")
    add("temp", 1.0, "c", "celsius")
    add("temp", 2.0, "f", "fahrenheit")
    add("temp", 3.0, "k", "kelvin")
}

private fun toCelsius(v: Double, id: Int): Double =
    if (id == 1) v else if (id == 2) (v - 32.0) * 5.0 / 9.0 else v - 273.15

private fun fromCelsius(c: Double, id: Int): Double =
    if (id == 1) c else if (id == 2) c * 9.0 / 5.0 + 32.0 else c + 273.15

private fun tryConvert(left: String, right: String): String? {
    val m = Regex("^([-+]?[0-9]*\\.?[0-9]+)\\s*([a-z0-9/]+)$").find(left.trim()) ?: return null
    val value = m.groupValues[1].toDoubleOrNull() ?: return null
    val from = UNITS[m.groupValues[2]] ?: return null
    val toName = right.trim()
    val to = UNITS[toName] ?: return null
    if (from.first != to.first) return null
    val out = if (from.first == "temp") {
        fromCelsius(toCelsius(value, from.second.toInt()), to.second.toInt())
    } else {
        value * from.second / to.second
    }
    return formatNumber(value) + " " + m.groupValues[2] + " = " + formatNumber(out) + " " + toName
}

fun convertUnits(raw: String): String? {
    val q = raw.lowercase(Locale.US).trim()
    for (sep in listOf(" to ", " in ", " ko ")) {
        var from = 0
        while (true) {
            val idx = q.indexOf(sep, from)
            if (idx < 0) break
            val r = tryConvert(q.substring(0, idx), q.substring(idx + sep.length))
            if (r != null) return r
            from = idx + 1
        }
    }
    return null
}

class ContactHit(val name: String, val number: String)

fun searchContacts(ctx: Context, q: String): List<ContactHit> {
    val out = ArrayList<ContactHit>()
    try {
        val c = ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER
            ),
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
            arrayOf("%" + q + "%"),
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC"
        )
        if (c != null) {
            try {
                while (c.moveToNext() && out.size < 4) {
                    val n = c.getString(0)
                    val num = c.getString(1)
                    if (n != null && num != null && out.none { it.number == num }) {
                        out.add(ContactHit(n, num))
                    }
                }
            } finally {
                c.close()
            }
        }
    } catch (e: Exception) {
    }
    return out
}

@Composable
private fun ExtraCard(label: String, value: String, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .padding(bottom = 10.dp)
            .glass(RoundedCornerShape(22.dp), Color(0x33000000), Color(0x44FFFFFF))
            .clickable { onClick() }
            .padding(16.dp)
    ) {
        Text(label, color = Color(0xFFB0B0B5), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(value, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Light, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text("Tap karke copy karo", color = Color(0xFF8E8E93), fontSize = 11.sp)
    }
}

@Composable
fun SpotlightExtras(query: String) {
    val ctx = LocalContext.current
    val math = remember(query) { evalMath(query) }
    val conv = remember(query) { convertUnits(query) }
    var granted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        )
    }
    val askPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    val hasLetters = query.any { it.isLetter() }
    val contacts by produceState(initialValue = emptyList<ContactHit>(), query, granted) {
        value = if (granted && hasLetters && query.length >= 2) {
            withContext(Dispatchers.IO) { searchContacts(ctx, query) }
        } else {
            emptyList()
        }
    }

    fun copy(t: String) {
        try {
            val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("spotlight", t))
            Toast.makeText(ctx, "Copy ho gaya", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
        }
    }

    Column(Modifier.fillMaxWidth()) {
        if (math != null) ExtraCard("CALCULATOR", "= " + math) { copy(math) }
        if (conv != null) ExtraCard("CONVERT", conv) { copy(conv.substringAfter("= ")) }
        if (contacts.isNotEmpty()) {
            Text(
                "Contacts",
                color = Color(0xFFB0B0B5),
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
            )
            contacts.forEach { c ->
                Row(
                    Modifier.fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .glass(RoundedCornerShape(18.dp), Color(0x33000000), Color(0x44FFFFFF))
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(c.name, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(c.number, color = Color(0xFF8E8E93), fontSize = 12.sp, maxLines = 1)
                    }
                    Text(
                        "Call",
                        color = Color(0xFF30D158),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            try {
                                val i = Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(c.number)))
                                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                ctx.startActivity(i)
                            } catch (e: Exception) {
                            }
                        }.padding(10.dp)
                    )
                    Text(
                        "SMS",
                        color = Color(0xFF0A84FF),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable {
                            try {
                                val i = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(c.number)))
                                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                ctx.startActivity(i)
                            } catch (e: Exception) {
                            }
                        }.padding(10.dp)
                    )
                }
            }
        }
        if (!granted && hasLetters && query.length >= 3) {
            Text(
                "Contacts bhi search karne ke liye tap karke permission do",
                color = Color(0xFF0A84FF),
                fontSize = 12.sp,
                modifier = Modifier.clickable { askPerm.launch(Manifest.permission.READ_CONTACTS) }
                    .padding(start = 4.dp, bottom = 10.dp)
            )
        }
    }
}
