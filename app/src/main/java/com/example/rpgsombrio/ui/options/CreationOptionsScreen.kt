@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.example.rpgsombrio.ui.options

import android.content.Context
import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import com.example.rpgsombrio.data.fitsSystem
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
import com.example.rpgsombrio.ui.components.TextInput
import com.example.rpgsombrio.ui.components.ToggleRow
import com.example.rpgsombrio.ui.components.listHeader
import com.example.rpgsombrio.ui.components.validSystemFilter
import com.example.rpgsombrio.ui.theme.Accent
import com.example.rpgsombrio.ui.theme.Hairline
import com.example.rpgsombrio.ui.theme.Ink
import com.example.rpgsombrio.ui.theme.Muted
import com.example.rpgsombrio.ui.theme.Panel

private const val FILTER_ALL = "Todos"
private const val FILTER_CONCEPT = "Classes / Conceitos"
private const val FILTER_ORIGIN = "Origens / Raças"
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
            .filter { sysFilter.isBlank() || it.fitsSystem(sysFilter) }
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
                "Raças, classes e origens",
                "Crie raças e classes e escolha em quais sistemas cada uma aparece",
                query,
                { query = it },
                "Criar raça / classe"
            ) {
                val targetSys = sysFilter.ifBlank { SheetStore.activeSystemId(prefs) }
                val defaultKind = when (kindFilter) {
                    FILTER_ORIGIN -> CreationOptionKind.ORIGIN
                    FILTER_BG -> CreationOptionKind.BACKGROUND
                    else -> CreationOptionKind.CONCEPT
                }
                val created = CreationOption(
                    id = CreationOptionStore.newId(),
                    systemId = targetSys,
                    systemIds = listOf(targetSys),
                    kind = defaultKind,
                    name = ""
                )
                options.add(0, created); persist(); openId = created.id
            }
            item { SystemFilterRow(sysOptions, sysFilter) { systemFilter = it } }
            item {
                ChipFilterRow(listOf(FILTER_ALL, FILTER_CONCEPT, FILTER_ORIGIN, FILTER_BG), kindFilter) { kindFilter = it }
            }
            if (filtered.isEmpty()) item {
                EmptyState("opção", "Nenhuma raça ou classe neste sistema", "Toque em Criar raça / classe para adicionar opções exclusivas deste sistema.")
            }
            items(filtered, key = { it.id }) { opt ->
                val primarySid = opt.effectiveSystemIds().firstOrNull() ?: SheetStore.activeSystemId(prefs)
                val profile = remember(primarySid) { SystemProfiles.resolve(prefs, primarySid) }
                val sysLabel = if (opt.isAllSystems) {
                    "Todos os sistemas"
                } else {
                    opt.effectiveSystemIds().joinToString(", ") { systemDisplayName(prefs, it) }
                }
                Card(
                    modifier = Modifier.fillMaxWidth().clickable { openId = opt.id },
                    colors = CardDefaults.cardColors(containerColor = Panel),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, Hairline)
                ) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(opt.name.ifBlank { "Sem nome" }, color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            InfoPill(CreationOptionKind.label(opt.kind, profile))
                            InfoPill(sysLabel)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CreationOptionEditor(
    modifier: Modifier,
    option: CreationOption,
    prefs: SharedPreferences,
    onChange: (CreationOption) -> Unit,
    onBack: () -> Unit,
    onDelete: () -> Unit
) {
    val sysOptions = remember { systemOptions(prefs) }
    val primarySid = option.effectiveSystemIds().firstOrNull() ?: SheetStore.activeSystemId(prefs)
    val profile = remember(primarySid) { SystemProfiles.resolve(prefs, primarySid) }
    val allItems = remember { SheetStore.loadItems(prefs) }
    val allSpells = remember { SheetStore.loadSpells(prefs) }
    val allTraits = remember { SheetStore.loadTraits(prefs) }

    LazyColumn(
        modifier.fillMaxSize().padding(horizontal = 18.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { EditorTopBar("Criador • ${option.name.ifBlank { "Nova raça / classe" }}", onBack, onDelete) }

        item {
            CollapsibleSection("IDENTIFICAÇÃO E TIPO", summary = option.name.ifBlank { "Defina nome e tipo" }) {
                TextInput("Nome (ex.: Elfo, Guerreiro, Clã Ventrue…)", option.name, { onChange(option.copy(name = it)) })
                Text("Categoria:", color = Muted, fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CreationOptionKind.all.forEach { k ->
                        FilterChip(
                            selected = option.kind == k,
                            onClick = { onChange(option.copy(kind = k)) },
                            label = { Text(CreationOptionKind.label(k, profile), fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                }
                TextInput("Descrição e habilidades", option.description, { onChange(option.copy(description = it)) }, singleLine = false, minLines = 3)
            }
        }

        item {
            val allowedIds = option.effectiveSystemIds()
            val sysSummary = if (allowedIds.isEmpty()) "Todos os sistemas"
            else allowedIds.joinToString(", ") { systemDisplayName(prefs, it) }
            CollapsibleSection("SISTEMAS ONDE APARECE", summary = sysSummary) {
                ToggleRow("Disponível em todos os sistemas", option.isAllSystems) { all ->
                    if (all) {
                        onChange(option.withSystems(emptyList()))
                    } else {
                        val active = SheetStore.activeSystemId(prefs)
                        onChange(option.withSystems(listOf(active)))
                    }
                }
                if (!option.isAllSystems) {
                    Text("Marque exatamente os sistemas onde esta opção deve aparecer na criação:", color = Muted, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        sysOptions.forEach { sys ->
                            val selected = sys.id in allowedIds
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = option.withSystemToggled(sys.id, !selected)
                                    // Evita ficar com lista vazia sem querer (que significaria "Todos os sistemas")
                                    if (next.effectiveSystemIds().isNotEmpty()) onChange(next)
                                },
                                label = { Text(sys.name, fontSize = 12.sp, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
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
            CollapsibleSection("VIDA, SALVAGUARDAS E PERÍCIAS", summary = "Dado de vida, perícias e idiomas", startExpanded = false) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("Dado de vida (ex.: 8, 10)", option.hitDie, { onChange(option.copy(hitDie = it.coerceAtLeast(0))) }, Modifier.weight(1f))
                    NumberField("PV base fixo (opcional)", option.baseHp, { onChange(option.copy(baseHp = it.coerceAtLeast(0))) }, Modifier.weight(1f))
                }
                if (profile.usesProficiency && profile.attributes.isNotEmpty()) {
                    Text("Salvaguardas proficientes:", color = Muted, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        profile.attributes.forEach { attr ->
                            val hasSave = attr.key in option.saveKeys
                            FilterChip(
                                selected = hasSave,
                                onClick = {
                                    val next = if (hasSave) option.saveKeys - attr.key else option.saveKeys + attr.key
                                    onChange(option.copy(saveKeys = next))
                                },
                                label = { Text(attr.abbr, fontSize = 12.sp) }
                            )
                        }
                    }
                }
                if (profile.skillTemplates.isNotEmpty()) {
                    Text("Perícias concedidas (toque para marcar):", color = Muted, fontSize = 12.sp)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        profile.skillTemplates.forEach { sk ->
                            val hasSkill = option.skillNames.any { it.equals(sk.name, ignoreCase = true) }
                            FilterChip(
                                selected = hasSkill,
                                onClick = {
                                    val next = if (hasSkill) option.skillNames.filterNot { it.equals(sk.name, ignoreCase = true) }
                                    else option.skillNames + sk.name
                                    onChange(option.copy(skillNames = next))
                                },
                                label = { Text(sk.name, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
                TextInput(
                    "Outras perícias (separadas por vírgula)",
                    option.skillNames.joinToString(", "),
                    { raw -> onChange(option.copy(skillNames = raw.split(',').map { it.trim() }.filter { it.isNotEmpty() })) }
                )
                TextInput("Idiomas concedidos", option.languages, { onChange(option.copy(languages = it)) })
                TextInput("Proficiências (armaduras, armas, ferramentas)", option.proficiencies, { onChange(option.copy(proficiencies = it)) })
            }
        }

        item {
            val sysItems = allItems.filter { it.fitsSystem(primarySid) }
            val sysSpells = allSpells.filter { it.fitsSystem(primarySid) }
            val sysTraits = allTraits.filter { it.fitsSystem(primarySid) }
            CollapsibleSection(
                "ITENS, MAGIAS E TRAÇOS INICIAIS",
                summary = "${option.itemIds.size} itens • ${option.spellIds.size} magias • ${option.traitIds.size} traços",
                startExpanded = false
            ) {
                if (sysItems.isNotEmpty()) {
                    Text("Equipamento inicial:", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        sysItems.forEach { item ->
                            val has = item.id in option.itemIds
                            FilterChip(
                                selected = has,
                                onClick = {
                                    onChange(option.copy(itemIds = if (has) option.itemIds - item.id else option.itemIds + item.id))
                                },
                                label = { Text(item.name, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
                if (sysSpells.isNotEmpty()) {
                    Text("Magias iniciais:", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        sysSpells.forEach { sp ->
                            val has = sp.id in option.spellIds
                            FilterChip(
                                selected = has,
                                onClick = {
                                    onChange(option.copy(spellIds = if (has) option.spellIds - sp.id else option.spellIds + sp.id))
                                },
                                label = { Text(sp.name, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
                if (sysTraits.isNotEmpty()) {
                    Text("Traços concedidos:", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        sysTraits.forEach { tr ->
                            val has = tr.id in option.traitIds
                            FilterChip(
                                selected = has,
                                onClick = {
                                    onChange(option.copy(traitIds = if (has) option.traitIds - tr.id else option.traitIds + tr.id))
                                },
                                label = { Text(tr.name, fontSize = 11.sp, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
                if (sysItems.isEmpty() && sysSpells.isEmpty() && sysTraits.isEmpty()) {
                    Text("Cadastre itens, magias ou traços no Acervo para vinculá-los aqui.", color = Muted, fontSize = 12.sp)
                }
            }
        }
    }
}
