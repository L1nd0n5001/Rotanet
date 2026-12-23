package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.PresentToAll
import androidx.compose.material.icons.filled.Router
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.TraceSessionState
import com.example.ui.theme.AmberPacket
import com.example.ui.theme.CardBorderBlue
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.DeepSpaceNavy
import com.example.ui.theme.ElectricCoral
import com.example.ui.theme.ElevatedSlate
import com.example.ui.theme.EmeraldLive
import com.example.ui.theme.IceWhite
import com.example.ui.theme.IndigoNode
import com.example.ui.theme.JetBrainsMonoFamily
import com.example.ui.theme.MidnightSurface
import com.example.ui.theme.MutedSteel

@Composable
fun DeviceProfileDashboard(
    state: TraceSessionState,
    onDeviceNameChange: (String) -> Unit,
    onPresentationChange: (String) -> Unit,
    onCustomServiceNameChange: (String) -> Unit,
    onToggleAutoDetectService: (Boolean) -> Unit,
    onApplyAndOpenTopology: () -> Unit,
    onBackHome: () -> Unit,
    modifier: Modifier = Modifier,
    onResetToRealName: () -> Unit = {}
) {
    val realHardwareName = state.telemetry.realDeviceName.trim()
    val devicePresets = buildList {
        if (realHardwareName.isNotBlank()) add(realHardwareName)
        add("PC-Aluno")
        add("Notebook-Prof")
        add("Lab-Redes 01")
    }.distinct()
    val presentationPresets = listOf(
        "Aula: Viagem do Pacote" to "Demonstração em aula: acompanhando o caminho do pacote desde este aparelho até o serviço requisitado.",
        "DNS + HTTPS" to "Este dispositivo consulta primeiro o servidor DNS para descobrir o IP e depois abre conexão HTTPS segura.",
        "Lab Diagnóstico" to "Estação verificando latência salto a salto, TTL dos roteadores e resposta do servidor destino."
    )
    val servicePresets = listOf(
        "Google Web (HTTPS)",
        "Servidor DNS (UDP/53)",
        "Portal Escolar",
        "API REST / Cloud",
        "Servidor de Arquivos"
    )

    val effectiveService = state.effectiveDestinationServiceName
    val displayDevice = state.deviceDisplayName.ifBlank { "Dispositivo" }

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier
            .fillMaxSize()
            .testTag("device_profile_dashboard")
    ) {
        // Header Row
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(
                    onClick = onBackHome,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("device_profile_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Voltar",
                        tint = CyberCyan
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Dispositivo & Serviço Requisitado",
                        style = MaterialTheme.typography.titleMedium,
                        color = IceWhite
                    )
                    Text(
                        text = "Personalize o nome do aparelho, apresentação e serviço destino",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedSteel
                    )
                }
            }
        }

        // Live Presentation Preview Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = ElevatedSlate),
                border = BorderStroke(1.2.dp, CyberCyan.copy(alpha = 0.65f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("presentation_preview_card")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.PresentToAll,
                            contentDescription = null,
                            tint = CyberCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "PRÉVIA DA APRESENTAÇÃO EM AULA",
                            style = MaterialTheme.typography.labelSmall,
                            color = CyberCyan
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Origin -> Requested Service visual strip
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            color = EmeraldLive.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, EmeraldLive.copy(alpha = 0.6f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PhoneAndroid,
                                    contentDescription = null,
                                    tint = EmeraldLive,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = "ORIGEM",
                                        fontSize = 9.sp,
                                        color = EmeraldLive,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = displayDevice,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = IceWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (state.telemetry.deviceIdentifier.isNotBlank()) {
                                        Text(
                                            text = state.telemetry.deviceIdentifier,
                                            fontFamily = JetBrainsMonoFamily,
                                            fontSize = 9.sp,
                                            color = MutedSteel,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Requisita",
                            tint = AmberPacket,
                            modifier = Modifier.size(18.dp)
                        )

                        Surface(
                            color = ElectricCoral.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ElectricCoral.copy(alpha = 0.6f)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudQueue,
                                    contentDescription = null,
                                    tint = ElectricCoral,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = "SERVIÇO DESTINO",
                                        fontSize = 9.sp,
                                        color = ElectricCoral,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = effectiveService,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = IceWhite,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (state.devicePresentation.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Surface(
                            color = DeepSpaceNavy.copy(alpha = 0.75f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, CardBorderBlue),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "“${state.devicePresentation}”",
                                style = MaterialTheme.typography.bodyMedium,
                                fontStyle = FontStyle.Italic,
                                color = IceWhite.copy(alpha = 0.92f),
                                fontSize = 12.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }
            }
        }

        // Card 1: Device Name & Presentation Editor
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                border = BorderStroke(1.dp, CardBorderBlue),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "1. NOME DO DISPOSITIVO & APRESENTAÇÃO",
                        style = MaterialTheme.typography.labelSmall,
                        color = EmeraldLive
                    )
                    if (realHardwareName.isNotBlank() || state.telemetry.deviceIdentifier.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        val hwText = listOfNotNull(
                            realHardwareName.takeIf { it.isNotBlank() },
                            state.telemetry.deviceIdentifier.takeIf { it.isNotBlank() }
                        ).joinToString(" • ")
                        Text(
                            text = "Hardware detectado: $hwText",
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.5.sp,
                            color = CyberCyan,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("detected_hardware_identity")
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = state.deviceDisplayName,
                        onValueChange = onDeviceNameChange,
                        singleLine = true,
                        label = { Text("Nome do Dispositivo (Origem)", fontSize = 12.sp) },
                        placeholder = { Text(realHardwareName.ifBlank { "Ex: Samsung SM-J600GT" }, fontSize = 12.sp) },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            color = IceWhite
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = EmeraldLive,
                            unfocusedBorderColor = CardBorderBlue,
                            focusedContainerColor = ElevatedSlate,
                            unfocusedContainerColor = ElevatedSlate,
                            cursorColor = EmeraldLive
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("device_name_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        if (state.hasCustomDeviceName && realHardwareName.isNotBlank()) {
                            FilterChip(
                                selected = false,
                                onClick = onResetToRealName,
                                label = {
                                    Text(
                                        "Usar nome real",
                                        fontSize = 11.sp,
                                        fontFamily = JetBrainsMonoFamily
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = CyberCyan.copy(alpha = 0.16f),
                                    labelColor = CyberCyan
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = false,
                                    borderColor = CyberCyan
                                ),
                                modifier = Modifier
                                    .height(34.dp)
                                    .testTag("reset_real_device_name_chip")
                            )
                        }
                        devicePresets.forEach { preset ->
                            val selected = state.deviceDisplayName.equals(preset, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { onDeviceNameChange(preset) },
                                label = { Text(preset, fontSize = 11.sp, fontFamily = JetBrainsMonoFamily) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = ElevatedSlate,
                                    labelColor = MutedSteel,
                                    selectedContainerColor = EmeraldLive.copy(alpha = 0.2f),
                                    selectedLabelColor = EmeraldLive
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = CardBorderBlue,
                                    selectedBorderColor = EmeraldLive
                                ),
                                modifier = Modifier.height(34.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    OutlinedTextField(
                        value = state.devicePresentation,
                        onValueChange = onPresentationChange,
                        minLines = 2,
                        maxLines = 4,
                        label = { Text("Apresentação da Aula / Dispositivo", fontSize = 12.sp) },
                        placeholder = { Text("Descreva o objetivo da demonstração para os alunos...", fontSize = 12.sp) },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = IceWhite),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = CyberCyan,
                            unfocusedBorderColor = CardBorderBlue,
                            focusedContainerColor = ElevatedSlate,
                            unfocusedContainerColor = ElevatedSlate,
                            cursorColor = CyberCyan
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("device_presentation_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        presentationPresets.forEach { (label, fullText) ->
                            val selected = state.devicePresentation == fullText
                            FilterChip(
                                selected = selected,
                                onClick = { onPresentationChange(fullText) },
                                label = { Text(label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = ElevatedSlate,
                                    labelColor = MutedSteel,
                                    selectedContainerColor = CyberCyan.copy(alpha = 0.2f),
                                    selectedLabelColor = CyberCyan
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = CardBorderBlue,
                                    selectedBorderColor = CyberCyan
                                ),
                                modifier = Modifier.height(34.dp)
                            )
                        }
                    }
                }
            }
        }

        // Card 2: Destination Service Name Editor
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MidnightSurface),
                border = BorderStroke(1.dp, CardBorderBlue),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "2. NOME DO DESTINO (SERVIÇO REQUISITADO)",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCoral
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Detectar serviço pela URL/IP",
                                style = MaterialTheme.typography.labelLarge,
                                color = IceWhite
                            )
                            Text(
                                text = if (state.autoDetectServiceName) {
                                    "Detectado: $effectiveService"
                                } else {
                                    "Usando nome personalizado abaixo"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (state.autoDetectServiceName) IndigoNode else AmberPacket
                            )
                        }
                        Switch(
                            checked = state.autoDetectServiceName,
                            onCheckedChange = onToggleAutoDetectService,
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = DeepSpaceNavy,
                                checkedTrackColor = CyberCyan
                            ),
                            modifier = Modifier.testTag("auto_detect_service_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = if (state.autoDetectServiceName) {
                            state.customDestinationServiceName.ifBlank { effectiveService }
                        } else {
                            state.customDestinationServiceName
                        },
                        onValueChange = onCustomServiceNameChange,
                        singleLine = true,
                        label = { Text("Nome do Serviço Requisitado no Destino", fontSize = 12.sp) },
                        placeholder = { Text("Ex: Servidor Web HTTPS, Portal Escolar", fontSize = 12.sp) },
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = JetBrainsMonoFamily,
                            color = IceWhite
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ElectricCoral,
                            unfocusedBorderColor = CardBorderBlue,
                            focusedContainerColor = ElevatedSlate,
                            unfocusedContainerColor = ElevatedSlate,
                            cursorColor = ElectricCoral
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dest_service_name_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                    ) {
                        servicePresets.forEach { preset ->
                            val selected = !state.autoDetectServiceName &&
                                state.customDestinationServiceName.equals(preset, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { onCustomServiceNameChange(preset) },
                                label = { Text(preset, fontSize = 11.sp, fontFamily = JetBrainsMonoFamily) },
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = ElevatedSlate,
                                    labelColor = MutedSteel,
                                    selectedContainerColor = ElectricCoral.copy(alpha = 0.2f),
                                    selectedLabelColor = ElectricCoral
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = CardBorderBlue,
                                    selectedBorderColor = ElectricCoral
                                ),
                                modifier = Modifier.height(34.dp)
                            )
                        }
                    }
                }
            }
        }

        // Bottom Actions
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
            ) {
                OutlinedButton(
                    onClick = onBackHome,
                    border = BorderStroke(1.dp, CardBorderBlue),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier
                        .weight(0.42f)
                        .height(48.dp)
                        .testTag("apply_profile_home_button")
                ) {
                    Text("Voltar", color = IceWhite, fontWeight = FontWeight.Bold)
                }

                Button(
                    onClick = onApplyAndOpenTopology,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = CyberCyan,
                        contentColor = DeepSpaceNavy
                    ),
                    contentPadding = PaddingValues(vertical = 12.dp),
                    modifier = Modifier
                        .weight(0.58f)
                        .height(48.dp)
                        .testTag("apply_profile_topology_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Router,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Ver Topologia", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
