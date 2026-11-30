package com.example.rpgsombrio.ui.systems

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.rpgsombrio.data.ALL_DICE_SIDES
import com.example.rpgsombrio.data.CharacterSheet
import com.example.rpgsombrio.data.CreationMethod
import com.example.rpgsombrio.data.CreationOption
import com.example.rpgsombrio.data.CreationOptionKind
import com.example.rpgsombrio.data.CreationOptionStore
import com.example.rpgsombrio.data.DND_POINT_COSTS
import com.example.rpgsombrio.data.ROLL_POOL
import com.example.rpgsombrio.data.ROLL_SUM
import com.example.rpgsombrio.data.RuleSystemCatalog
import com.example.rpgsombrio.data.RuleSystemKind
import com.example.rpgsombrio.data.SheetStore
import com.example.rpgsombrio.data.UserAttribute
import com.example.rpgsombrio.data.UserResource
import com.example.rpgsombrio.data.UserSkill
import com.example.rpgsombrio.data.UserSystem
import com.example.rpgsombrio.data.UserSystemStore
import com.example.rpgsombrio.data.WizardStep
import com.example.rpgsombrio.data.canStepBase
import com.example.rpgsombrio.data.checkCreation
import com.example.rpgsombrio.data.creationRuleFor
import com.example.rpgsombrio.data.startCreation
import com.example.rpgsombrio.data.stepBaseScore
import com.example.rpgsombrio.data.toProfile
import com.example.rpgsombrio.ui.components.AddRowButton
import com.example.rpgsombrio.ui.components.CollapsibleSection
import com.example.rpgsombrio.ui.components.ConfirmDeleteDialog
import com.example.rpgsombrio.ui.components.EditorTopBar
import com.example.rpgsombrio.ui.components.EmptyHint
import com.example.rpgsombrio.ui.components.InfoPill
import com.example.rpgsombrio.ui.components.NumberField
import com.example.rpgsombrio.ui.components.ScreenHeader
import com.example.rpgsombrio.ui.components.TextInput
import com.example.rpgsombrio.ui.components.ToggleRow
import com.example.rpgsombrio.ui.components.replaced
import com.example.rpgsombrio.ui.components.without
import com.example.rpgsombrio.ui.options.CreationOptionEditor
import com.example.rpgsombrio.ui.theme.Accent
import com.example.rpgsombrio.ui.theme.Hairline
import com.example.rpgsombrio.ui.theme.Ink
import com.example.rpgsombrio.ui.theme.Muted
import com.example.rpgsombrio.ui.theme.Panel
import com.example.rpgsombrio.ui.theme.Panel2

/** Aba "Sistemas": biblioteca de sistemas do usuário + modelos de fábrica + importação/exportação JSON. */
@Composable
internal fun SystemsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val prefs = remember { context.getSharedPreferences("rpg_local", Context.MODE_PRIVATE) }
    val systems = remember { mutableStateListOf<UserSystem>().apply { addAll(UserSystemStore.load(prefs)) } }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteTarget by remember { mutableStateOf<UserSystem?>(null) }
    var blockedUse by remember { mutableStateOf<Pair<UserSystem, Int>?>(null) }
    var lockedByCharacters by remember { mutableStateOf(false) }
    var activeId by remember { mutableStateOf(SheetStore.activeSystemId(prefs)) }
    var importingJson by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importError by remember { mutableStateOf(false) }
    var exportedJson by remember { mutableStateOf<String?>(null) }

    val usage = remember {
        (SheetStore.loadCharacters(prefs).map { it.systemId } + SheetStore.loadMonsters(prefs).map { it.systemId })
            .groupingBy { it }.eachCount()
    }
    fun persist() = UserSystemStore.save(prefs, systems.toList())

    val current = systems.firstOrNull { it.id == openId }
    BackHandler(enabled = current != null) { openId = null }

    if (current != null) {
        SystemEditor(
            modifier, current,
            onChange = { updated ->
                val i = systems.indexOfFirst { it.id == updated.id }
                if (i >= 0) { systems[i] = updated; persist() }
            },
            onExport = { exportedJson = UserSystemStore.exportJson(current) },
            onBack = { openId = null },
            onDelete = {
                val used = usage[current.id] ?: 0
                if (used > 0) blockedUse = current to used else deleteTarget = current
            }
        )
    } else {
        LazyColumn(
            modifier.fillMaxSize().padding(horizontal = 18.dp),
            contentPadding = PaddingValues(top = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item { ScreenHeader("Ferramentas do mestre", "Sistemas", "Crie sistemas próprios, importe modelos em JSON ou parta de um modelo pronto.") }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { val s = UserSystemStore.blank(); systems.add(0, s); persist(); openId = s.id },
                        modifier = Modifier.weight(1f)
                    ) { Icon(Icons.Default.Add, null); Spacer(Modifier.width(6.dp)); Text("Novo em branco") }
                    OutlinedButton(
                        onClick = { importText = ""; importError = false; importingJson = true },
                        modifier = Modifier.weight(1f)
                    ) { Text("Importar JSON") }
                }
            }
            if (systems.isNotEmpty()) item { Text("MEUS SISTEMAS", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp) }
            items(systems, key = { it.id }) { system ->
                SystemCard(
                    title = system.name, description = system.description,
                    structure = "${system.attributes.size} atributos • ${system.resources.size} recursos • ${system.skills.size} perícias",
                    isActive = system.id == activeId, usedBy = usage[system.id] ?: 0,
                    onOpen = { openId = system.id }
                ) {
                    if (system.id != activeId) FilledTonalButton(onClick = {
                        if (SheetStore.setActiveSystem(prefs, system.id)) activeId = system.id else lockedByCharacters = true
                    }) { Text("Usar na campanha") }
                    OutlinedButton(onClick = {
                        val copy = UserSystemStore.duplicateOf(prefs, system.id)
                        systems.add(0, copy); persist()
                    }) { Text("Duplicar") }
                }
            }
            item { Text("MODELOS PRONTOS", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp) }
            items(
                RuleSystemCatalog.systems.filter { it.kind != RuleSystemKind.CUSTOM && it.kind != RuleSystemKind.GENERIC },
                key = { it.id }
            ) { def ->
                SystemCard(
                    title = def.name, description = def.description,
                    structure = "${def.attributes.size} atributos • ${def.resources.size} recursos • modelo pronto",
                    isActive = def.id == activeId, usedBy = usage[def.id] ?: 0, onOpen = null
                ) {
                    if (def.id != activeId) FilledTonalButton(onClick = {
                        if (SheetStore.setActiveSystem(prefs, def.id)) activeId = def.id else lockedByCharacters = true
                    }) { Text("Usar na campanha") }
                    OutlinedButton(onClick = {
                        val copy = UserSystemStore.duplicateOf(prefs, def.id)
                        systems.add(0, copy); persist(); openId = copy.id
                    }) { Text("Copiar e editar") }
                }
            }
            item { Text("EXEMPLOS PRONTOS PARA IMPORTAR (ETAPA 6)", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp) }
            items(UserSystemStore.exampleTemplates(), key = { it.name }) { tpl ->
                SystemCard(
                    title = tpl.name, description = tpl.description,
                    structure = "${tpl.attributes.size} atributos • ${tpl.resources.size} recursos • exemplo",
                    isActive = false, usedBy = 0, onOpen = null
                ) {
                    OutlinedButton(onClick = {
                        val added = tpl.copy(id = UserSystemStore.newId())
                        systems.add(0, added); persist(); openId = added.id
                    }) { Text("Adicionar aos meus sistemas") }
                }
            }
        }
    }

    if (importingJson) {
        AlertDialog(
            onDismissRequest = { importingJson = false },
            title = { Text("Importar sistema em JSON") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Cole o conteúdo JSON do sistema abaixo:", color = Muted, fontSize = 13.sp)
                    TextInput("JSON do sistema", importText, { importText = it; importError = false }, singleLine = false, minLines = 5)
                    if (importError) Text("JSON inválido. Verifique a estrutura e tente novamente.", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val imported = UserSystemStore.importJson(importText)
                    if (imported != null) {
                        systems.add(0, imported); persist(); importingJson = false; openId = imported.id
                    } else importError = true
                }) { Text("Importar") }
            },
            dismissButton = { TextButton(onClick = { importingJson = false }) { Text("Cancelar") } }
        )
    }

    exportedJson?.let { json ->
        AlertDialog(
            onDismissRequest = { exportedJson = null },
            title = { Text("JSON do sistema") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Copie este JSON para compartilhar ou fazer backup do sistema:", color = Muted, fontSize = 13.sp)
                    Text(json.take(900) + if (json.length > 900) "
..." else "", color = Ink, fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { clipboard.setText(AnnotatedString(json)); exportedJson = null }) { Text("Copiar tudo") }
            },
            dismissButton = { TextButton(onClick = { exportedJson = null }) { Text("Fechar") } }
        )
    }

    deleteTarget?.let { target ->
        ConfirmDeleteDialog(target.name, "este sistema", onConfirm = {
            systems.removeAll { it.id == target.id }
            persist()
            if (openId == target.id) openId = null
            deleteTarget = null
        }, onDismiss = { deleteTarget = null })
    }
    if (lockedByCharacters) {
        AlertDialog(
            onDismissRequest = { lockedByCharacters = false },
            title = { Text("Sistema da campanha fixo") },
            text = { Text("A campanha ativa já tem personagens, então o sistema dela não muda. Crie outra campanha com este sistema ou mova os personagens para outra campanha.") },
            confirmButton = { TextButton(onClick = { lockedByCharacters = false }) { Text("Entendi") } }
        )
    }
    blockedUse?.let { (system, count) ->
        AlertDialog(
            onDismissRequest = { blockedUse = null },
            title = { Text("Sistema em uso") },
            text = { Text("${system.name} está vinculado a $count ficha(s) ou criatura(s). Troque o sistema delas antes de excluir.") },
            confirmButton = { TextButton(onClick = { blockedUse = null }) { Text("Entendi") } }
        )
    }
}

@Composable
private fun SystemCard(
    title: String, description: String, structure: String,
    isActive: Boolean, usedBy: Int, onOpen: (() -> Unit)?,
    actions: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().let { if (onOpen != null) it.clickable(onClick = onOpen) else it },
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, if (isActive) Accent.copy(alpha = .7f) else Hairline)
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title.ifBlank { "Sem nome" }, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (description.isNotBlank()) Text(description, color = Muted, fontSize = 13.sp)
            Text(structure, color = Accent, fontSize = 12.sp)
            if (isActive || usedBy > 0) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (isActive) InfoPill("Sistema da campanha")
                if (usedBy > 0) InfoPill("$usedBy fichas")
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
        }
    }
}

@Composable
private fun AttributePicker(attributes: List<UserAttribute>, selectedKey: String, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val label = attributes.firstOrNull { it.key == selectedKey }?.abbr?.ifBlank { "?" } ?: "Sem atributo"
    Box {
        OutlinedButton(onClick = { open = true }) { Text(label, maxLines = 1) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text("Sem atributo") }, onClick = { onSelect(""); open = false })
            attributes.forEach { a ->
                DropdownMenuItem(text = { Text("${a.abbr} — ${a.label}") }, onClick = { onSelect(a.key); open = false })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SystemEditor(
    modifier: Modifier,
    system: UserSystem,
    onChange: (UserSystem) -> Unit,
    onExport: () -> Unit,
    onBack: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("rpg_local", Context.MODE_PRIVATE) }
    val allOptions = remember { mutableStateListOf<CreationOption>().apply { addAll(CreationOptionStore.load(prefs)) } }
    var editingOptionId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteOptionTarget by remember { mutableStateOf<CreationOption?>(null) }
    fun persistOptions() = CreationOptionStore.save(prefs, allOptions.toList())

    val editingOpt = allOptions.firstOrNull { it.id == editingOptionId }
    if (editingOpt != null) {
        BackHandler { editingOptionId = null }
        CreationOptionEditor(
            modifier = modifier,
            option = editingOpt,
            prefs = prefs,
            onChange = { updated ->
                val idx = allOptions.indexOfFirst { it.id == updated.id }
                if (idx >= 0) { allOptions[idx] = updated; persistOptions() }
            },
            onBack = { editingOptionId = null },
            onDelete = { deleteOptionTarget = editingOpt }
        )
        deleteOptionTarget?.let { target ->
            ConfirmDeleteDialog(target.name, "esta opção", onConfirm = {
                allOptions.removeAll { it.id == target.id }
                persistOptions()
                editingOptionId = null
                deleteOptionTarget = null
            }, onDismiss = { deleteOptionTarget = null })
        }
        return
    }

    val spec = system.creationSpec
    fun updateSpec(next: com.example.rpgsombrio.data.CreationSpec) = onChange(system.copy(creationSpec = next))

    LazyColumn(
        modifier.fillMaxSize().padding(horizontal = 18.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { EditorTopBar("Sistema • ${system.name.ifBlank { "sem nome" }}", onBack, onDelete) }

        item {
            OutlinedButton(onClick = onExport, modifier = Modifier.fillMaxWidth()) {
                Text("Exportar sistema em JSON")
            }
        }

        item {
            CollapsibleSection("BÁSICO", summary = system.name) {
                TextInput("Nome do sistema", system.name, { onChange(system.copy(name = it)) })
                TextInput("Descrição", system.description, { onChange(system.copy(description = it)) }, singleLine = false, minLines = 2)
                TextInput("Rótulo do conceito (Classe, Clã, Arquétipo…)", system.conceptLabel, { onChange(system.copy(conceptLabel = it)) })
                TextInput("Rótulo da origem (Raça, Linhagem…)", system.originLabel, { onChange(system.copy(originLabel = it)) })
            }
        }

        item {
            CollapsibleSection("BLOCOS DA FICHA", summary = "Escolha o que as fichas deste sistema mostram", startExpanded = false) {
                ToggleRow("Nível e proficiência", system.usesLevels) { onChange(system.copy(usesLevels = it)) }
                ToggleRow("Classe de armadura (CA)", system.usesArmorClass) { onChange(system.copy(usesArmorClass = it)) }
                ToggleRow("Perícias", system.usesSkills) { onChange(system.copy(usesSkills = it)) }
                ToggleRow("Ataques", system.usesAttacks) { onChange(system.copy(usesAttacks = it)) }
                ToggleRow("Magias (Grimório)", system.usesSpells) { onChange(system.copy(usesSpells = it)) }
                ToggleRow("Inventário", system.usesInventory) { onChange(system.copy(usesInventory = it)) }
                ToggleRow("Vantagens e desvantagens", system.usesTraits) { onChange(system.copy(usesTraits = it)) }
                if (system.usesTraits) {
                    NumberField("Orçamento de pontos (0 = sem limite)", system.traitBudget,
                        { onChange(system.copy(traitBudget = it.coerceAtLeast(0))) })
                    ToggleRow("Modo bloqueante (impede estourar pontos)", system.strictTraitBudget) {
                        onChange(system.copy(strictTraitBudget = it))
                    }
                    Text("Vantagens gastam pontos; desvantagens devolvem. No modo bloqueante, vantagens acima do saldo ficam travadas até escolher desvantagens.",
                        color = Muted, fontSize = 13.sp)
                }
            }
        }

        item {
            CollapsibleSection("ATRIBUTOS", summary = "${system.attributes.size} atributos", startExpanded = false) {
                if (system.attributes.isEmpty()) EmptyHint("Nenhum atributo. Adicione abaixo.")
                system.attributes.forEachIndexed { index, a ->
                    fun update(next: UserAttribute) = onChange(system.copy(attributes = system.attributes.replaced(index, next)))
                    Surface(color = Panel2, shape = RoundedCornerShape(14.dp)) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextInput("Nome", a.label, { update(a.copy(label = it)) }, Modifier.weight(1f))
                                IconButton(onClick = { onChange(system.copy(attributes = system.attributes.without(index))) }) {
                                    Icon(Icons.Default.Close, "Remover atributo", tint = Muted)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextInput("Sigla", a.abbr, { update(a.copy(abbr = it.take(5))) }, Modifier.weight(1f))
                                NumberField("Padrão", a.default, { update(a.copy(default = it)) }, Modifier.weight(1f))
                            }
                            TextInput(
                                "Categoria / grupo (ex.: Físicos, Sociais, Mentais)",
                                a.group,
                                { update(a.copy(group = it)) }
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                NumberField("Mín. (0 = livre)", a.min ?: 0, { update(a.copy(min = if (it == 0) null else it)) }, Modifier.weight(1f))
                                NumberField("Máx. (0 = livre)", a.max ?: 0, { update(a.copy(max = if (it == 0) null else it)) }, Modifier.weight(1f))
                            }
                            ToggleRow("Calcula modificador", a.hasModifier) { update(a.copy(hasModifier = it)) }
                            if (a.hasModifier) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    NumberField("Base", a.modBase, { update(a.copy(modBase = it)) }, Modifier.weight(1f))
                                    NumberField("Divisor", a.modDivisor, { update(a.copy(modDivisor = it.coerceAtLeast(1))) }, Modifier.weight(1f))
                                }
                                Text("Modificador = piso((valor − base) ÷ divisor). D&D: base 10 e divisor 2.", color = Muted, fontSize = 13.sp)
                            }
                        }
                    }
                }
                AddRowButton("Adicionar atributo") {
                    val n = system.attributes.size + 1
                    onChange(system.copy(attributes = system.attributes + UserAttribute(UserSystemStore.newKey(), "Atributo $n", "AT$n")))
                }
            }
        }

        item {
            val activeInSystem = allOptions.filter { it.fitsSystem(system.id) }
            val otherOptions = allOptions.filterNot { it.fitsSystem(system.id) }
            CollapsibleSection(
                "RAÇAS, CLASSES E ANTECEDENTES",
                summary = "${activeInSystem.size} disponíveis neste sistema",
                startExpanded = false
            ) {
                Text(
                    "Crie raças, classes e antecedentes exclusivos para ${system.name} ou selecione quais opções existentes aparecem nele.",
                    color = Muted,
                    fontSize = 12.sp
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(onClick = {
                        val created = CreationOption(
                            id = CreationOptionStore.newId(),
                            systemId = system.id,
                            systemIds = listOf(system.id),
                            kind = CreationOptionKind.CONCEPT,
                            name = ""
                        )
                        allOptions.add(0, created); persistOptions(); editingOptionId = created.id
                    }) { Text("+ Criar ${system.conceptLabel.ifBlank { "Classe" }}") }

                    OutlinedButton(onClick = {
                        val created = CreationOption(
                            id = CreationOptionStore.newId(),
                            systemId = system.id,
                            systemIds = listOf(system.id),
                            kind = CreationOptionKind.ORIGIN,
                            name = ""
                        )
                        allOptions.add(0, created); persistOptions(); editingOptionId = created.id
                    }) { Text("+ Criar ${system.originLabel.ifBlank { "Raça / Origem" }}") }

                    OutlinedButton(onClick = {
                        val created = CreationOption(
                            id = CreationOptionStore.newId(),
                            systemId = system.id,
                            systemIds = listOf(system.id),
                            kind = CreationOptionKind.BACKGROUND,
                            name = ""
                        )
                        allOptions.add(0, created); persistOptions(); editingOptionId = created.id
                    }) { Text("+ Criar Antecedente") }
                }

                if (activeInSystem.isEmpty()) {
                    EmptyHint("Nenhuma raça ou classe vinculada a este sistema ainda.")
                } else {
                    Text("Ativos neste sistema (toque para editar):", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    activeInSystem.forEach { opt ->
                        val kindName = when (opt.kind) {
                            CreationOptionKind.ORIGIN -> system.originLabel.ifBlank { "Origem" }
                            CreationOptionKind.BACKGROUND -> "Antecedente"
                            else -> system.conceptLabel.ifBlank { "Classe" }
                        }
                        Row(
                            Modifier.fillMaxWidth().clickable { editingOptionId = opt.id }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(opt.name.ifBlank { "Sem nome" }, color = Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                Text(kindName + if (opt.isAllSystems) " • Global" else "", color = Muted, fontSize = 12.sp)
                            }
                            if (!opt.isAllSystems) {
                                IconButton(onClick = {
                                    val idx = allOptions.indexOfFirst { it.id == opt.id }
                                    if (idx >= 0) {
                                        allOptions[idx] = opt.withSystemToggled(system.id, false)
                                        persistOptions()
                                    }
                                }) {
                                    Icon(Icons.Default.Close, "Remover deste sistema", tint = Muted)
                                }
                            }
                        }
                    }
                }

                if (otherOptions.isNotEmpty()) {
                    Text("Importar de outros sistemas (toque para ativar aqui):", color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        otherOptions.take(24).forEach { opt ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val idx = allOptions.indexOfFirst { it.id == opt.id }
                                    if (idx >= 0) {
                                        allOptions[idx] = opt.withSystemToggled(system.id, true)
                                        persistOptions()
                                    }
                                },
                                label = { Text("+ ${opt.name}", fontSize = 11.sp, maxLines = 1, softWrap = false) }
                            )
                        }
                    }
                }
            }
        }

        item {
            val activeMethod = spec.defaultMethod.ifBlank { CreationMethod.FREE }
            val distinctGroups = system.attributes.map { it.group.trim() }.filter { it.isNotEmpty() }.distinct()
            val usesGroupBudgets = spec.groupBudgets.isNotEmpty()
            val useDndCosts = spec.costs.isNotEmpty()

            CollapsibleSection(
                "CRIAÇÃO DE PERSONAGEM",
                summary = CreationMethod.label(activeMethod),
                startExpanded = false
            ) {
                Text("Métodos permitidos na campanha:", color = Muted, fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CreationMethod.all.forEach { m ->
                        val allowed = m in spec.allowedMethods || (spec.allowedMethods.isEmpty() && m == activeMethod)
                        FilterChip(
                            selected = allowed,
                            onClick = {
                                val nextAllowed = if (allowed) (spec.allowedMethods - m).ifEmpty { listOf(CreationMethod.FREE) }
                                else (spec.allowedMethods + m).distinct()
                                val nextDefault = if (activeMethod in nextAllowed) activeMethod else nextAllowed.first()
                                updateSpec(spec.copy(allowedMethods = nextAllowed, defaultMethod = nextDefault))
                            },
                            label = { Text(CreationMethod.label(m), fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                }
                Text("Método padrão:", color = Muted, fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    CreationMethod.all.forEach { m ->
                        FilterChip(
                            selected = activeMethod == m,
                            onClick = {
                                val nextAllowed = (spec.allowedMethods + m).distinct()
                                updateSpec(spec.copy(allowedMethods = nextAllowed, defaultMethod = m))
                            },
                            label = { Text(CreationMethod.label(m), fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                if (activeMethod != CreationMethod.FREE) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField("Mín. base", spec.minBase, { updateSpec(spec.copy(minBase = it)) }, Modifier.weight(1f))
                        NumberField("Máx. base", spec.maxBase, { updateSpec(spec.copy(maxBase = it.coerceAtLeast(spec.minBase))) }, Modifier.weight(1f))
                        NumberField("Teto final", spec.finalCap ?: 0, { updateSpec(spec.copy(finalCap = if (it <= 0) null else it)) }, Modifier.weight(1f))
                    }
                }

                if (activeMethod == CreationMethod.POINT_BUY) {
                    ToggleRow("Tabela de custos progressiva D&D (8–15)", useDndCosts) { enabled ->
                        updateSpec(spec.copy(costs = if (enabled) DND_POINT_COSTS else emptyMap()))
                    }
                    if (!useDndCosts) {
                        NumberField("Custo por ponto acima do mínimo", spec.costPerStep, { updateSpec(spec.copy(costPerStep = it.coerceAtLeast(1))) })
                    }
                    if (distinctGroups.isNotEmpty()) {
                        ToggleRow("Orçamento separado por grupo de atributos", usesGroupBudgets) { enabled ->
                            val nextBudgets = if (enabled) {
                                distinctGroups.associateWith { spec.groupBudgets[it] ?: 5 }
                            } else emptyMap()
                            updateSpec(spec.copy(groupBudgets = nextBudgets))
                        }
                    }
                    if (usesGroupBudgets && distinctGroups.isNotEmpty()) {
                        distinctGroups.forEach { grp ->
                            NumberField(
                                "Pontos do grupo "$grp"",
                                spec.groupBudgets[grp] ?: 0,
                                { pts -> updateSpec(spec.copy(groupBudgets = spec.groupBudgets + (grp to pts.coerceAtLeast(0)))) }
                            )
                        }
                    } else {
                        NumberField("Orçamento total de pontos", spec.budget, { updateSpec(spec.copy(budget = it.coerceAtLeast(0))) })
                        if (distinctGroups.isEmpty()) {
                            Text("Dica: preencha "Categoria / grupo" nos atributos para habilitar orçamento por grupo.", color = Muted, fontSize = 12.sp)
                        }
                    }
                }

                if (activeMethod == CreationMethod.STANDARD_ARRAY) {
                    TextInput(
                        "Array padrão (separado por vírgula)",
                        spec.array.joinToString(", "),
                        { raw ->
                            val nums = raw.split(',').mapNotNull { it.trim().toIntOrNull() }
                            if (nums.isNotEmpty()) updateSpec(spec.copy(array = nums))
                        }
                    )
                }

                if (activeMethod == CreationMethod.ROLL) {
                    TextInput("Fórmula de rolagem (ex.: 4d6)", spec.rollFormula, { updateSpec(spec.copy(rollFormula = it)) })
                }

                NumberField("Perícias proficientes na criação (0 = livre)", spec.skillCount, { updateSpec(spec.copy(skillCount = it.coerceAtLeast(0))) })
                TextInput("Fórmula de PV inicial (ex.: DADO_VIDA + CON)", spec.initialHpFormula, { updateSpec(spec.copy(initialHpFormula = it)) })

                Text("Passos ativos no assistente:", color = Muted, fontSize = 12.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    WizardStep.all.forEach { st ->
                        val enabled = st in spec.enabledSteps
                        FilterChip(
                            selected = enabled,
                            onClick = {
                                val next = if (enabled) (spec.enabledSteps - st).ifEmpty { listOf(WizardStep.REVIEW) }
                                else (spec.enabledSteps + st).distinct()
                                updateSpec(spec.copy(enabledSteps = next))
                            },
                            label = { Text(WizardStep.label(st), fontSize = 12.sp, maxLines = 1, softWrap = false) }
                        )
                    }
                }

                // Mini-simulador / pré-visualização da criação (Etapa 2)
                if (activeMethod == CreationMethod.POINT_BUY && system.attributes.isNotEmpty()) {
                    val simProfile = remember(system) { system.toProfile() }
                    val simRule = remember(simProfile) { creationRuleFor(simProfile) }
                    val simKeys = simProfile.attributes.map { it.key }
                    var simSheet by remember(system.id, activeMethod, spec.budget, spec.groupBudgets, spec.minBase, spec.maxBase, spec.costs, spec.costPerStep) {
                        mutableStateOf(startCreation(CharacterSheet(id = "sim", systemId = system.id), simRule, simKeys))
                    }
                    val simCheck = checkCreation(simRule, simSheet.baseAttributes, simKeys)

                    Column(
                        Modifier.fillMaxWidth().background(Panel2, RoundedCornerShape(12.dp)).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("MINI-SIMULADOR DE CRIAÇÃO", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Text("Gasto simulado: ${simCheck.spent} / ${simCheck.budget} pts", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        simProfile.attributes.forEach { attr ->
                            val v = simSheet.baseAttributes[attr.key] ?: simRule.minBase
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${attr.abbr} (${attr.group.ifBlank { "Geral" }})", color = Ink, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                IconButton(
                                    onClick = { simSheet = stepBaseScore(simSheet, simRule, simKeys, attr.key, -1) },
                                    enabled = canStepBase(simSheet, simRule, simKeys, attr.key, -1),
                                    modifier = Modifier.size(28.dp)
                                ) { Icon(Icons.Default.Remove, null, modifier = Modifier.size(16.dp)) }
                                Text("$v", color = Accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp))
                                IconButton(
                                    onClick = { simSheet = stepBaseScore(simSheet, simRule, simKeys, attr.key, +1) },
                                    enabled = canStepBase(simSheet, simRule, simKeys, attr.key, +1),
                                    modifier = Modifier.size(28.dp)
                                ) { Icon(Icons.Default.Add, null, modifier = Modifier.size(16.dp)) }
                            }
                        }
                    }
                }
            }
        }

        item {
            CollapsibleSection("RECURSOS", summary = "${system.resources.size} recursos", startExpanded = false) {
                if (system.resources.isEmpty()) EmptyHint("Nenhum recurso (vida, mana, sanidade…).")
                system.resources.forEachIndexed { index, r ->
                    fun update(next: UserResource) = onChange(system.copy(resources = system.resources.replaced(index, next)))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextInput("Nome", r.label, { update(r.copy(label = it)) }, Modifier.weight(1f))
                        NumberField("Máx. padrão", r.defaultMax, { update(r.copy(defaultMax = it.coerceAtLeast(0))) }, Modifier.weight(0.7f))
                        IconButton(onClick = { onChange(system.copy(resources = system.resources.without(index))) }) {
                            Icon(Icons.Default.Close, "Remover recurso", tint = Muted)
                        }
                    }
                }
                AddRowButton("Adicionar recurso") {
                    onChange(system.copy(resources = system.resources + UserResource(UserSystemStore.newKey(), "Novo recurso", 10)))
                }
            }
        }

        item {
            CollapsibleSection("PERÍCIAS", summary = "${system.skills.size} perícias", startExpanded = false) {
                if (system.skills.isEmpty()) EmptyHint("Nenhuma perícia.")
                system.skills.forEachIndexed { index, skill ->
                    fun update(next: UserSkill) = onChange(system.copy(skills = system.skills.replaced(index, next)))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextInput("Nome", skill.name, { update(skill.copy(name = it)) }, Modifier.weight(1f))
                        AttributePicker(system.attributes, skill.attributeKey) { update(skill.copy(attributeKey = it)) }
                        IconButton(onClick = { onChange(system.copy(skills = system.skills.without(index))) }) {
                            Icon(Icons.Default.Close, "Remover perícia", tint = Muted)
                        }
                    }
                }
                AddRowButton("Adicionar perícia") { onChange(system.copy(skills = system.skills + UserSkill("Nova perícia"))) }
                Text("Fichas já criadas recebem as perícias novas pelo botão "Adicionar perícias do sistema".", color = Muted, fontSize = 13.sp)
            }
        }

        item {
            CollapsibleSection("DADOS E FÓRMULAS EDITÁVEIS", summary = system.dice.joinToString(" ") { "d$it" }, startExpanded = false) {
                ALL_DICE_SIDES.chunked(4).forEach { rowDice ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        rowDice.forEach { sides ->
                            FilterChip(
                                selected = sides in system.dice,
                                onClick = { onChange(system.copy(dice = if (sides in system.dice) system.dice - sides else system.dice + sides)) },
                                label = { Text("d$sides") }
                            )
                        }
                    }
                }
                TextInput("Fórmula de teste padrão", system.testFormula, { onChange(system.copy(testFormula = it)) })
                TextInput("Fórmula de iniciativa", system.initiativeFormula, { onChange(system.copy(initiativeFormula = it)) })
                TextInput("Fórmula de ataque padrão", system.attackFormula, { onChange(system.copy(attackFormula = it)) })
                TextInput("Fórmula de dano padrão", system.damageFormula, { onChange(system.copy(damageFormula = it)) })
                Text("Exemplo: 1d20 + DES + PROF. A sigla de um atributo vale o seu modificador (ou o valor, se não calcula modificador). " +
                    "Use SIGLA_VAL para o valor bruto do atributo.", color = Muted, fontSize = 13.sp)
                ToggleRow("Reserva de dados (conta sucessos)", system.rollStyle == ROLL_POOL) {
                    onChange(system.copy(rollStyle = if (it) ROLL_POOL else ROLL_SUM))
                }
                if (system.rollStyle == ROLL_POOL) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField("Lados do dado", system.poolSides, { onChange(system.copy(poolSides = it.coerceIn(2, 1000))) }, Modifier.weight(1f))
                        NumberField("Sucesso a partir de", system.poolTarget, { onChange(system.copy(poolTarget = it.coerceIn(2, system.poolSides))) }, Modifier.weight(1f))
                    }
                    Text("Testes de atributo e perícia rolam uma reserva: atributo + pontos da perícia dados; cada dado com o valor de sucesso ou mais conta um sucesso.",
                        color = Muted, fontSize = 13.sp)
                }
            }
        }
    }
}
