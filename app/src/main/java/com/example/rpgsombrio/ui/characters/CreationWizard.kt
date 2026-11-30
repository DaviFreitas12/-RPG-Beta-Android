package com.example.rpgsombrio.ui.characters

import android.content.SharedPreferences
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.rpgsombrio.data.CharacterSheet
import com.example.rpgsombrio.data.CreationOption
import com.example.rpgsombrio.data.CreationOptionKind
import com.example.rpgsombrio.data.CreationOptionStore
import com.example.rpgsombrio.data.CreationRule
import com.example.rpgsombrio.data.ResourceValue
import com.example.rpgsombrio.data.SheetStore
import com.example.rpgsombrio.data.SystemProfile
import com.example.rpgsombrio.data.WizardStep
import com.example.rpgsombrio.data.applyCreationOptions
import com.example.rpgsombrio.data.calculateInitialHp
import com.example.rpgsombrio.data.canSelectTrait
import com.example.rpgsombrio.data.checkCreation
import com.example.rpgsombrio.data.checkCreationSkills
import com.example.rpgsombrio.data.checkTraitBudget
import com.example.rpgsombrio.data.finalizeCreation
import com.example.rpgsombrio.data.fitsSystem
import com.example.rpgsombrio.data.traitCostLabel
import com.example.rpgsombrio.engine.RpgEngine
import com.example.rpgsombrio.ui.avatar.AvatarView
import com.example.rpgsombrio.ui.components.InfoPill
import com.example.rpgsombrio.ui.components.NumberField
import com.example.rpgsombrio.ui.components.TextInput
import com.example.rpgsombrio.ui.components.replaced
import com.example.rpgsombrio.ui.theme.Accent
import com.example.rpgsombrio.ui.theme.Brand
import com.example.rpgsombrio.ui.theme.Hairline
import com.example.rpgsombrio.ui.theme.Ink
import com.example.rpgsombrio.ui.theme.Muted
import com.example.rpgsombrio.ui.theme.Night
import com.example.rpgsombrio.ui.theme.Panel
import com.example.rpgsombrio.ui.theme.Panel2

/**
 * Assistente de criação em passos (Etapa 4 — v0.11.3).
 * Monta os passos dinamicamente a partir da especificação do sistema, salva rascunho a cada passo
 * e bloqueia a finalização até que todos os requisitos obrigatórios e orçamentos estejam válidos.
 */
@Composable
internal fun CreationWizard(
    sheet: CharacterSheet,
    profile: SystemProfile,
    rule: CreationRule,
    prefs: SharedPreferences,
    onChange: (CharacterSheet) -> Unit,
    onOpenFullAppearance: () -> Unit
) {
    val engine = remember { RpgEngine() }
    val allOptions = CreationOptionStore.load(prefs).filter { it.fitsSystem(sheet.systemId) }
    val allTraits = remember { SheetStore.loadTraits(prefs).filter { it.fitsSystem(sheet.systemId) } }
    val allItems = remember { SheetStore.loadItems(prefs).filter { it.fitsSystem(sheet.systemId) } }
    val allSpells = remember { SheetStore.loadSpells(prefs).filter { it.fitsSystem(sheet.systemId) } }

    // Passos ativos filtrados pelo que o sistema realmente usa
    val activeSteps = remember(profile, rule) {
        rule.enabledSteps.filter { step ->
            when (step) {
                WizardStep.ATTRIBUTES -> profile.attributes.isNotEmpty()
                WizardStep.SKILLS -> profile.usesSkills && sheet.skills.any { it.fitsSystem(sheet.systemId) }
                WizardStep.TRAITS -> profile.usesTraits
                WizardStep.VITALS -> profile.resources.isNotEmpty()
                WizardStep.GEAR -> profile.usesInventory || profile.usesSpells
                else -> true
            }
        }.ifEmpty { listOf(WizardStep.CONCEPT, WizardStep.REVIEW) }
    }

    val stepIndex = sheet.wizardStep.coerceIn(0, activeSteps.lastIndex)
    val currentStep = activeSteps[stepIndex]

    fun goTo(nextIdx: Int) {
        onChange(sheet.copy(wizardStep = nextIdx.coerceIn(0, activeSteps.lastIndex)))
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, Accent.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ASSISTENTE DE CRIAÇÃO • RASCUNHO", color = Accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    Text("Passo ${stepIndex + 1} de ${activeSteps.size}: ${WizardStep.label(currentStep)}", color = Ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
                InfoPill("${((stepIndex + 1) * 100) / activeSteps.size}%")
            }

            // Barra de navegação rápida entre passos
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(activeSteps.indices.toList()) { idx ->
                    val step = activeSteps[idx]
                    FilterChip(
                        selected = idx == stepIndex,
                        onClick = { goTo(idx) },
                        label = { Text("${idx + 1}. ${WizardStep.label(step)}", fontSize = 11.sp) }
                    )
                }
            }

            when (currentStep) {
                WizardStep.CONCEPT -> {
                    TextInput("Nome do personagem (obrigatório)", sheet.name, { onChange(sheet.copy(name = it)) })

                    val concepts = allOptions.filter { it.kind == CreationOptionKind.CONCEPT }
                    if (concepts.isNotEmpty()) {
                        Text(CreationOptionKind.label(CreationOptionKind.CONCEPT, profile), color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(concepts, key = { it.id }) { opt ->
                                FilterChip(
                                    selected = sheet.conceptOptionId == opt.id,
                                    onClick = {
                                        val selected = listOfNotNull(
                                            opt,
                                            allOptions.firstOrNull { it.id == sheet.originOptionId },
                                            allOptions.firstOrNull { it.id == sheet.backgroundOptionId }
                                        )
                                        val applied = applyCreationOptions(sheet.copy(conceptOptionId = opt.id), selected, profile, rule, engine)
                                        onChange(applied)
                                    },
                                    label = { Text(opt.name) }
                                )
                            }
                        }
                    }
                    TextInput(profile.conceptLabel, sheet.concept, { onChange(sheet.copy(concept = it)) })

                    val origins = allOptions.filter { it.kind == CreationOptionKind.ORIGIN }
                    if (origins.isNotEmpty()) {
                        Text(CreationOptionKind.label(CreationOptionKind.ORIGIN, profile), color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(origins, key = { it.id }) { opt ->
                                FilterChip(
                                    selected = sheet.originOptionId == opt.id,
                                    onClick = {
                                        val selected = listOfNotNull(
                                            allOptions.firstOrNull { it.id == sheet.conceptOptionId },
                                            opt,
                                            allOptions.firstOrNull { it.id == sheet.backgroundOptionId }
                                        )
                                        val applied = applyCreationOptions(sheet.copy(originOptionId = opt.id), selected, profile, rule, engine)
                                        onChange(applied)
                                    },
                                    label = { Text(opt.name) }
                                )
                            }
                        }
                    }
                    TextInput(profile.originLabel, sheet.origin, { onChange(sheet.copy(origin = it)) })

                    val backgrounds = allOptions.filter { it.kind == CreationOptionKind.BACKGROUND }
                    if (backgrounds.isNotEmpty()) {
                        Text("Antecedente", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(backgrounds, key = { it.id }) { opt ->
                                FilterChip(
                                    selected = sheet.backgroundOptionId == opt.id,
                                    onClick = {
                                        val selected = listOfNotNull(
                                            allOptions.firstOrNull { it.id == sheet.conceptOptionId },
                                            allOptions.firstOrNull { it.id == sheet.originOptionId },
                                            opt
                                        )
                                        val applied = applyCreationOptions(sheet.copy(backgroundOptionId = opt.id), selected, profile, rule, engine)
                                        onChange(applied)
                                    },
                                    label = { Text(opt.name) }
                                )
                            }
                        }
                    }
                    TextInput("Antecedente / histórico", sheet.background, { onChange(sheet.copy(background = it)) })
                    if (allOptions.isEmpty()) {
                        Text(
                            "Nenhuma raça ou classe cadastrada para ${profile.name}. Você pode digitar livremente acima ou cadastrar em Campanha > Sistemas.",
                            color = Muted,
                            fontSize = 12.sp
                        )
                    }
                }

                WizardStep.ATTRIBUTES -> {
                    CreationPanel(sheet, profile, rule, onChange, showFinalizeButton = false)
                }

                WizardStep.SKILLS -> {
                    val visibleSkills = sheet.skills.withIndex().filter { it.value.fitsSystem(sheet.systemId) }
                    val profCount = visibleSkills.count { it.value.proficient }
                    if (rule.skillCount > 0) {
                        Row(Modifier.fillMaxWidth().background(Panel2, RoundedCornerShape(10.dp)).padding(10.dp)) {
                            Text("Perícias escolhidas", color = Muted, modifier = Modifier.weight(1f))
                            Text(
                                "$profCount / ${rule.skillCount}",
                                color = if (profCount > rule.skillCount) MaterialTheme.colorScheme.error else Accent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    visibleSkills.forEach { (idx, sk) ->
                        val canCheck = sk.proficient || rule.skillCount <= 0 || profCount < rule.skillCount
                        Row(
                            Modifier.fillMaxWidth().clickable(enabled = canCheck) {
                                onChange(sheet.copy(skills = sheet.skills.replaced(idx, sk.copy(proficient = !sk.proficient))))
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = sk.proficient,
                                enabled = canCheck,
                                onCheckedChange = { checked ->
                                    onChange(sheet.copy(skills = sheet.skills.replaced(idx, sk.copy(proficient = checked))))
                                },
                                colors = CheckboxDefaults.colors(checkedColor = Accent, checkmarkColor = Night)
                            )
                            Text(sk.name, color = if (canCheck) Ink else Muted, modifier = Modifier.weight(1f))
                        }
                    }
                }

                WizardStep.TRAITS -> {
                    val linked = sheet.traitIds.mapNotNull { id -> allTraits.firstOrNull { it.id == id } }
                    val budgetCheck = checkTraitBudget(rule.traitBudget, linked, rule.strictTraitBudget)
                    if (rule.traitBudget > 0) {
                        Row(Modifier.fillMaxWidth().background(Panel2, RoundedCornerShape(10.dp)).padding(10.dp)) {
                            Text("Saldo de pontos", color = Muted, modifier = Modifier.weight(1f))
                            Text(
                                "${budgetCheck.spent} / ${rule.traitBudget} pts",
                                color = if (!budgetCheck.valid) MaterialTheme.colorScheme.error else Accent,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (allTraits.isEmpty()) {
                        Text("Nenhuma vantagem ou desvantagem cadastrada no Acervo para este sistema.", color = Muted, fontSize = 13.sp)
                    } else {
                        allTraits.forEach { trait ->
                            val has = trait.id in sheet.traitIds
                            val allowed = has || canSelectTrait(rule.traitBudget, linked, trait, rule.strictTraitBudget)
                            Row(
                                Modifier.fillMaxWidth().clickable(enabled = allowed) {
                                    if (allowed) {
                                        onChange(sheet.copy(traitIds = if (has) sheet.traitIds - trait.id else sheet.traitIds + trait.id))
                                    }
                                },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = has,
                                    enabled = allowed,
                                    onCheckedChange = {
                                        if (allowed) {
                                            onChange(sheet.copy(traitIds = if (has) sheet.traitIds - trait.id else sheet.traitIds + trait.id))
                                        }
                                    },
                                    colors = CheckboxDefaults.colors(checkedColor = Accent, checkmarkColor = Night)
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(trait.name.ifBlank { "Sem nome" }, color = if (allowed) Ink else Muted)
                                    Text(
                                        "${if (trait.isAdvantage) "Vantagem" else "Desvantagem"} • ${traitCostLabel(trait)}",
                                        color = if (!allowed) MaterialTheme.colorScheme.error else Muted,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    }
                }

                WizardStep.VITALS -> {
                    val primary = profile.resources.firstOrNull()
                    if (primary != null && rule.initialHpFormula.isNotBlank()) {
                        val suggested = calculateInitialHp(sheet, profile, rule.initialHpFormula, engine)
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Fórmula: ${rule.initialHpFormula}", color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            if (suggested != null) {
                                OutlinedButton(onClick = {
                                    onChange(sheet.copy(resources = sheet.resources + (primary.key to ResourceValue(suggested, suggested))))
                                }) { Text("Calcular ($suggested)") }
                            }
                        }
                    }
                    profile.resources.forEach { res ->
                        val cur = sheet.resources[res.key] ?: ResourceValue(res.defaultMax, res.defaultMax)
                        NumberField("${res.label} inicial", cur.max, { v ->
                            val safe = v.coerceAtLeast(1)
                            onChange(sheet.copy(resources = sheet.resources + (res.key to ResourceValue(safe, safe))))
                        })
                    }
                    if (profile.usesArmorClass) {
                        NumberField("Classe de Armadura (CA)", sheet.armorClass, { onChange(sheet.copy(armorClass = it.coerceAtLeast(0))) })
                    }
                }

                WizardStep.GEAR -> {
                    if (profile.usesInventory) {
                        Text("Itens iniciais (${sheet.inventory.size} selecionados)", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        allItems.take(12).forEach { item ->
                            val has = sheet.inventory.any { it.itemId == item.id }
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    onChange(sheet.copy(inventory = if (has) sheet.inventory.filterNot { it.itemId == item.id } else sheet.inventory + com.example.rpgsombrio.data.InventoryEntry(item.id)))
                                },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = has, onCheckedChange = {
                                    onChange(sheet.copy(inventory = if (has) sheet.inventory.filterNot { it.itemId == item.id } else sheet.inventory + com.example.rpgsombrio.data.InventoryEntry(item.id)))
                                })
                                Text(item.name, color = Ink, fontSize = 14.sp)
                            }
                        }
                    }
                    if (profile.usesSpells) {
                        Text("Magias iniciais (${sheet.spellIds.size} selecionadas)", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        allSpells.take(12).forEach { sp ->
                            val has = sp.id in sheet.spellIds
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    onChange(sheet.copy(spellIds = if (has) sheet.spellIds - sp.id else sheet.spellIds + sp.id))
                                },
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = has, onCheckedChange = {
                                    onChange(sheet.copy(spellIds = if (has) sheet.spellIds - sp.id else sheet.spellIds + sp.id))
                                })
                                Text(sp.name, color = Ink, fontSize = 14.sp)
                            }
                        }
                    }
                }

                WizardStep.APPEARANCE -> {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        AvatarView(sheet.look, 64.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Avatar e descrição visual", color = Ink, fontWeight = FontWeight.SemiBold)
                            OutlinedButton(onClick = onOpenFullAppearance) { Text("Abrir editor completo na aba Perfil") }
                        }
                    }
                    TextInput("Descrição física resumida", sheet.appearance, { onChange(sheet.copy(appearance = it)) }, singleLine = false, minLines = 2)
                }

                WizardStep.REVIEW -> {
                    val keys = profile.attributes.map { it.key }
                    val labels = profile.attributes.associate { it.key to it.abbr }
                    val attrCheck = checkCreation(rule, sheet.baseAttributes, keys, labels)
                    val profCount = sheet.skills.count { it.fitsSystem(sheet.systemId) && it.proficient }
                    val skillError = checkCreationSkills(rule, profCount)
                    val linkedTraits = sheet.traitIds.mapNotNull { id -> allTraits.firstOrNull { it.id == id } }
                    val traitCheck = checkTraitBudget(rule.traitBudget, linkedTraits, rule.strictTraitBudget)

                    val issues = buildList {
                        if (sheet.name.isBlank()) add("Informe o nome do personagem.")
                        addAll(attrCheck.problems)
                        if (skillError != null) add(skillError)
                        if (!traitCheck.valid && traitCheck.message != null) add(traitCheck.message)
                    }

                    Surface(color = Panel2, shape = RoundedCornerShape(12.dp)) {
                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(sheet.name.ifBlank { "Sem nome" }, color = Ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            val subtitle = listOf(sheet.concept, sheet.origin, sheet.background).filter { it.isNotBlank() }.joinToString(" • ")
                            if (subtitle.isNotBlank()) Text(subtitle, color = Accent, fontSize = 13.sp)
                            Text("Atributos: ${attrCheck.spent}/${attrCheck.budget} pts • Perícias: $profCount • Traços: ${linkedTraits.size}", color = Muted, fontSize = 12.sp)
                        }
                    }

                    if (issues.isEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.Check, null, tint = Accent)
                            Text("Tudo pronto! Você pode finalizar a criação.", color = Accent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        }
                    } else {
                        issues.forEach { msg ->
                            Text("• $msg", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                        }
                    }

                    Button(
                        onClick = { finalizeCreation(sheet, rule, keys, labels)?.let(onChange) },
                        enabled = issues.isEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = Brand),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Finalizar criação") }
                }
            }

            // Botões Anterior / Próximo
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (stepIndex > 0) {
                    OutlinedButton(onClick = { goTo(stepIndex - 1) }, modifier = Modifier.weight(1f)) {
                        Text("Anterior")
                    }
                }
                if (stepIndex < activeSteps.lastIndex) {
                    Button(
                        onClick = { goTo(stepIndex + 1) },
                        colors = ButtonDefaults.buttonColors(containerColor = Brand),
                        modifier = Modifier.weight(1f)
                    ) { Text("Próximo") }
                }
            }
        }
    }
}
