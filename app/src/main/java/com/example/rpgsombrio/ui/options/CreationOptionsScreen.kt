package com.example.rpgsombrio.ui.options

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.rpgsombrio.data.CreationOption
import com.example.rpgsombrio.data.CreationOptionKind
import com.example.rpgsombrio.data.CreationOptionStore
import com.example.rpgsombrio.data.SheetStore
import com.example.rpgsombrio.data.SystemProfiles
import com.example.rpgsombrio.data.systemDisplayName
import com.example.rpgsombrio.data.systemOptions
import com.example.rpgsombrio.ui.components.ChipFilterRow
import com.example.rpgsombrio.ui.components.CollapsibleSection
import com.example.rpgsombrio.ui.components.ConfirmDeleteDialog
import com.example.rpgsombrio.ui.components.EditorTopBar
import com.example.rpgsombrio.ui.components.EmptyState
import com.example.rpgsombrio.ui.components.InfoPill
import com.example.rpgsombrio.ui.components.NumberField
import com.example.rpgsombrio.ui.components.SystemFilterRow
import com.example.rpgsombrio.ui.components.SystemPickerDialog
import com.example.rpgsombrio.ui.components.TextInput
import com.example.rpgsombrio.ui.components.fitsFilter
import com.example.rpgsombrio.ui.components.listHeader
import com.example.rpgsombrio.ui.components.signed
import com.example.rpgsombrio.ui.components.validSystemFilter
import com.example.rpgsombrio.ui.theme.Accent
import com.example.rpgsombrio.ui.theme.Hairline
import com.example.rpgsombrio.ui.theme.Ink
import com.example.rpgsombrio.ui.theme.Muted
import com.example.rpgsombrio.ui.theme.Panel

private const val FILTER_ALL = "Todos"
private const val FILTER_CONCEPT = "Classes / Conceitos"
private const val FILTER_ORIGIN = "Origens"
private const val FILTER_BG = "Antecedentes"

@Composable
internal fun CreationOptionsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("rpg_local", Context.MODE_PRIVATE) }
    val options = remember { mutableStateListOf<CreationOption>().apply { addAll(CreationOptionStore.load(prefs)) } }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var kindFilter by rememberSaveable { mutableStateOf(FILTER_ALL) }
    var systemFilter by rememberSaveable { mutableStateOf(SheetStore.activeSystemId(prefs)) }
    val sysOptions = remember { systemOptions(prefs) }
    var deleteTarget by remember { mutableStateOf<CreationOption?>(null) }
    fun persist() = CreationOptionStore.save(prefs, options.toList())

    val current = options.firstOrNull { it.id == openId }
    BackHandler(enabled = current != null) { openId = null }

    if (current != null) {
        CreationOptionEditor(
            modifier = modifier,
            option = current,
            prefs = prefs,
            onChange = { updated ->
                val i = options.indexOfFirst { it.id == updated.id }
                if (i >= 0) { options[i] = updated; persist() }
            },
            onBack = { openId = null },
            onDelete = { deleteTarget = current }
        )
    } else {
        val sysFilter = validSystemFilter(sysOptions, systemFilter)
        val filtered = options
            .filter { fitsFilter(it.systemId, sysFilter) }
            .filter {
                when (kindFilter) {
                    FILTER_CONCEPT -> it.kind == CreationOptionKind.CONCEPT
                    FILTER_ORIGIN -> it.kind == CreationOptionKind.ORIGIN
                    FILTER_BG -> it.kind == CreationOptionKind.BACKGROUND
                    else -> true
                }
            }
            .filter { listOf(it.name, it.description).any { t -> t.contains(query, ignoreCase = true) } }
            .sortedWith(compareBy<CreationOption>({ it.kind }, { it.name.lowercase() }))

        LazyColumn(
            modifier.fillMaxSize().padding(horizontal = 18.dp),
            contentPadding = PaddingValues(top = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            listHeader(
                "Catálogo de criação",
                "Classes e origens",
                "Opções que concedem bônus, perícias, PV e equipamentos na criação",
                query,
                { query = it },
                "Nova opção"
            ) {
                val targetSys = sysFilter.ifBlank { SheetStore.activeSystemId(prefs) }
                val created = CreationOption(
                    id = CreationOptionStore.newId(),
                    systemId = targetSys,
                    kind = CreationOptionKind.CONCEPT,
                    name = "Nova opção"
                )
                options.add(0, created); persist(); openId = created.id
            }
            item { SystemFilterRow(sysOptions, sysFilter) { systemFilter = it } }
            item {
                ChipFilterRow(listOf(FILTER_ALL, FILTER_CONCEPT, FILTER_ORIGIN, FILTER_BG), kindFilter) { kindFilter = it }
            }
            if (filtered.isEmpty()) item {
                EmptyState("opção", "Nenhuma opção encontrada", "Toque em Nova opção para cadastrar classes, origens ou antecedentes.")
            }
            items(filtered, key = { it.id }) { opt ->
                val profile = remember(opt.systemId) { SystemProfiles.resolve(prefs, opt.systemId.ifBlank { "dnd5e" }) }
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { openId = opt.id },
                    colors = CardDefaults.cardColors(containerColor = Panel),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Hairline)
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(opt.name.ifBlank { "Sem nome" }, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            InfoPill(CreationOptionKind.label(opt.kind, profile))
                            InfoPill(if (opt.systemId.isBlank()) "Todos os sistemas" else systemDisplayName(prefs, opt.systemId))
                            if (opt.hitDie > 0) InfoPill("d${opt.hitDie}")
                        }
                        if (opt.description.isNotBlank()) Text(opt.description, color = Muted, fontSize = 13.sp, maxLines = 2)
                    }
                }
            }
        }
    }

    deleteTarget?.let { target ->
        ConfirmDeleteDialog(target.name, "esta opção", onConfirm = {
            options.removeAll { it.id == target.id }
            persist()
            if (openId == target.id) openId = null
            deleteTarget = null
        }, onDismiss = { deleteTarget = null })
    }
}

@Composable
private fun CreationOptionEditor(
    modifier: Modifier,
    option: CreationOption,
    prefs: android.content.SharedPreferences,
    onChange: (CreationOption) -> Unit,
    onBack: () -> Unit,
    onDelete: () -> Unit
) {
    val profile = remember(option.systemId) { SystemProfiles.resolve(prefs, option.systemId.ifBlank { "dnd5e" }) }
    var pickingSystem by remember { mutableStateOf(false) }

    LazyColumn(
        modifier.fillMaxSize().padding(horizontal = 18.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { EditorTopBar("Opção • ${option.name.ifBlank { "sem nome" }}", onBack, onDelete) }

        item {
            CollapsibleSection("BÁSICO", summary = option.name) {
                TextInput("Nome", option.name, { onChange(option.copy(name = it)) })
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CreationOptionKind.all.forEach { k ->
                        FilterChip(
                            selected = option.kind == k,
                            onClick = { onChange(option.copy(kind = k)) },
                            label = { Text(CreationOptionKind.label(k, profile), fontSize = 12.sp) }
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Sistema", color = Muted, fontSize = 13.sp)
                        Text(
                            if (option.systemId.isBlank()) "Todos os sistemas" else systemDisplayName(prefs, option.systemId),
                            color = Ink,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    TextButton(onClick = { pickingSystem = true }) { Text("Alterar") }
                }
                TextInput("Descrição", option.description, { onChange(option.copy(description = it)) }, singleLine = false, minLines = 3)
            }
        }

        if (profile.attributes.isNotEmpty()) {
            item {
                CollapsibleSection("BÔNUS DE ATRIBUTOS", summary = "${option.attributeBonuses.size} bônus", startExpanded = false) {
                    profile.attributes.forEach { attr ->
                        val cur = option.attributeBonuses[attr.key] ?: 0
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${attr.abbr} — ${attr.label}", color = Ink, modifier = Modifier.weight(1f))
                            NumberField(
                                "Bônus",
                                cur,
                                { v ->
                                    val next = if (v == 0) option.attributeBonuses - attr.key else option.attributeBonuses + (attr.key to v)
                                    onChange(option.copy(attributeBonuses = next))
                                },
                                Modifier.weight(0.6f)
                            )
                        }
                    }
                }
            }
        }

        item {
            CollapsibleSection("VIDA, PERÍCIAS E PROFICIÊNCIAS", summary = "Dado de vida, perícias e idiomas", startExpanded = false) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("Dado de vida (ex.: 8, 10)", option.hitDie, { onChange(option.copy(hitDie = it.coerceAtLeast(0))) }, Modifier.weight(1f))
                    NumberField("PV base fixo (opcional)", option.baseHp, { onChange(option.copy(baseHp = it.coerceAtLeast(0))) }, Modifier.weight(1f))
                }
                TextInput(
                    "Perícias concedidas (separadas por vírgula)",
                    option.skillNames.joinToString(", "),
                    { raw -> onChange(option.copy(skillNames = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() })) }
                )
                TextInput("Idiomas concedidos", option.languages, { onChange(option.copy(languages = it)) })
                TextInput("Proficiências (armaduras, armas, ferramentas)", option.proficiencies, { onChange(option.copy(proficiencies = it)) })
            }
        }
    }

    if (pickingSystem) {
        SystemPickerDialog(
            title = "Sistema da opção",
            options = systemOptions(prefs),
            currentId = option.systemId,
            campaignId = SheetStore.activeSystemId(prefs),
            allowAll = true,
            onPick = { pickingSystem = false; onChange(option.copy(systemId = it)) },
            onDismiss = { pickingSystem = false }
        )
    }
}
