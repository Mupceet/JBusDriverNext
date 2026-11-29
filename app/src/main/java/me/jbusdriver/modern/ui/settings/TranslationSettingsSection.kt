package me.jbusdriver.modern.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.jbusdriver.R
import me.jbusdriver.modern.data.translation.LIBRE_TRANSLATE_DEFAULT_URL
import me.jbusdriver.modern.data.translation.LanguageCatalog
import me.jbusdriver.modern.data.translation.TranslationProvider
import me.jbusdriver.modern.data.translation.TranslatorConfig
import me.jbusdriver.modern.ui.browser.rememberWebOpener
import me.jbusdriver.modern.ui.components.SelectableDropdownItem

/**
 * 设置页"翻譯"分组:供应商选择 + 各家凭据表单(儲存/測試翻譯)、
 * 自动翻译开关、目标语言(簡體/繁體/English)。Adapted from komi-store (Apache-2.0).
 */
@Composable
internal fun TranslationSettingsCard(
    translateByDefault: Boolean,
    provider: TranslationProvider,
    targetLang: String,
    effectiveTargetLang: String,
    youdaoAppKey: String,
    youdaoAppSecret: String,
    libreBaseUrl: String,
    libreApiKey: String,
    deeplAuthKey: String,
    microsoftKey: String,
    microsoftRegion: String,
    testRunning: Boolean,
    onTranslateByDefaultChange: (Boolean) -> Unit,
    onProviderChange: (TranslationProvider) -> Unit,
    onTargetLangChange: (String) -> Unit,
    onSaveYoudao: (appKey: String, appSecret: String) -> Unit,
    onSaveLibre: (baseUrl: String, apiKey: String) -> Unit,
    onSaveDeepl: (key: String) -> Unit,
    onSaveMicrosoft: (key: String, region: String) -> Unit,
    onTest: (TranslatorConfig) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
        )
    ) {
        Column {
            // Header — 与其他设置卡片一致:主色图标 + 半粗标题
            Row(
                modifier = Modifier.padding(start = 16.dp, top = 14.dp, end = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    painterResource(R.drawable.translate_24px),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(R.string.settings_translation_section),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
            SwitchRow(
                label = stringResource(R.string.settings_translation_default),
                checked = translateByDefault,
                onCheckedChange = onTranslateByDefaultChange
            )
            ProviderRow(provider = provider, onProviderChange = onProviderChange)
            when (provider) {
                TranslationProvider.GOOGLE -> GoogleForm(
                    testRunning,
                    effectiveTargetLang,
                    onTest,
                    provider
                )

                TranslationProvider.YOUDAO -> YoudaoForm(
                    youdaoAppKey,
                    youdaoAppSecret,
                    testRunning,
                    effectiveTargetLang,
                    onSaveYoudao,
                    onTest,
                    provider
                )

                TranslationProvider.LIBRE -> LibreForm(
                    libreBaseUrl,
                    libreApiKey,
                    testRunning,
                    effectiveTargetLang,
                    onSaveLibre,
                    onTest,
                    provider
                )

                TranslationProvider.DEEPL -> DeeplForm(
                    deeplAuthKey,
                    testRunning,
                    effectiveTargetLang,
                    onSaveDeepl,
                    onTest,
                    provider
                )

                TranslationProvider.MICROSOFT -> MicrosoftForm(
                    microsoftKey,
                    microsoftRegion,
                    testRunning,
                    effectiveTargetLang,
                    onSaveMicrosoft,
                    onTest,
                    provider
                )
            }
            TargetLangRow(targetLang = targetLang, onTargetLangChange = onTargetLangChange)
        }
    }
}

@Composable
private fun ProviderRow(
    provider: TranslationProvider,
    onProviderChange: (TranslationProvider) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = true }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            stringResource(R.string.settings_translation_provider),
            style = MaterialTheme.typography.bodyLarge
        )
        Box {
            Text(
                providerLabel(provider),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                TranslationProvider.entries.forEach { candidate ->
                    SelectableDropdownItem(
                        label = providerLabel(candidate),
                        selected = candidate == provider,
                        onClick = {
                            onProviderChange(candidate)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun providerLabel(provider: TranslationProvider): String = when (provider) {
    TranslationProvider.GOOGLE -> stringResource(R.string.settings_translation_provider_builtin)
    TranslationProvider.YOUDAO -> stringResource(R.string.settings_translation_provider_youdao)
    TranslationProvider.LIBRE -> stringResource(R.string.settings_translation_provider_libre)
    TranslationProvider.DEEPL -> stringResource(R.string.settings_translation_provider_deepl)
    TranslationProvider.MICROSOFT -> stringResource(R.string.settings_translation_provider_microsoft)
}

@Composable
private fun FormColumn(content: @Composable () -> Unit) {
    Column(
        modifier = Modifier.padding(start = 14.dp, top = 4.dp, end = 14.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) { content() }
}

@Composable
private fun TestButton(enabled: Boolean, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled) {
        Text(stringResource(R.string.settings_translation_test))
    }
}

@Composable
private fun GoogleForm(
    testRunning: Boolean,
    effectiveTarget: String,
    onTest: (TranslatorConfig) -> Unit,
    provider: TranslationProvider,
) {
    FormColumn {
        Text(
            stringResource(R.string.settings_translation_builtin_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TestButton(enabled = !testRunning) {
            onTest(TranslatorConfig(provider, effectiveTarget))
        }
    }
}

@Composable
private fun YoudaoForm(
    savedKey: String, savedSecret: String, testRunning: Boolean, effectiveTarget: String,
    onSave: (String, String) -> Unit,
    onTest: (TranslatorConfig) -> Unit,
    provider: TranslationProvider,
) {
    var key by remember(savedKey) { mutableStateOf(savedKey) }
    // 密钥走 state 型 SecureTextField（旧 VisualTransformation 系 TextField 已弃用）；
    // remember(saved) 保持旧语义：外部保存值变化时重置输入
    val secretState = remember(savedSecret) { TextFieldState(savedSecret) }
    FormColumn {
        OutlinedTextField(
            value = key,
            onValueChange = { key = it },
            label = { Text(stringResource(R.string.settings_translation_youdao_app_key)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedSecureTextField(
            state = secretState,
            label = { Text(stringResource(R.string.settings_translation_youdao_app_secret)) },
            modifier = Modifier.fillMaxWidth()
        )
        TestButton(enabled = !testRunning) {
            onTest(
                TranslatorConfig(
                    provider,
                    effectiveTarget,
                    youdaoAppKey = key.trim(),
                    youdaoAppSecret = secretState.text.trim().toString()
                )
            )
        }
        Button(
            onClick = { onSave(key.trim(), secretState.text.trim().toString()) },
            enabled = key.isNotBlank() && secretState.text.isNotBlank(),
        ) { Text(stringResource(R.string.settings_translation_save)) }
    }
}

@Composable
private fun LibreForm(
    savedUrl: String, savedApiKey: String, testRunning: Boolean, effectiveTarget: String,
    onSave: (String, String) -> Unit,
    onTest: (TranslatorConfig) -> Unit,
    provider: TranslationProvider,
) {
    var url by remember(savedUrl) { mutableStateOf(savedUrl) }
    val apiKeyState = remember(savedApiKey) { TextFieldState(savedApiKey) }
    FormColumn {
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            label = { Text(stringResource(R.string.settings_translation_libre_base_url)) },
            placeholder = { Text(LIBRE_TRANSLATE_DEFAULT_URL) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
        )
        OutlinedSecureTextField(
            state = apiKeyState,
            label = { Text(stringResource(R.string.settings_translation_libre_api_key)) },
            modifier = Modifier.fillMaxWidth()
        )
        TestButton(enabled = !testRunning) {
            onTest(
                TranslatorConfig(
                    provider,
                    effectiveTarget,
                    libreBaseUrl = url.trim().ifBlank { LIBRE_TRANSLATE_DEFAULT_URL },
                    libreApiKey = apiKeyState.text.trim().toString()
                )
            )
        }
        Button(onClick = { onSave(url.trim(), apiKeyState.text.trim().toString()) }) {
            Text(
                stringResource(R.string.settings_translation_save)
            )
        }
    }
}

@Composable
private fun DeeplForm(
    savedKey: String, testRunning: Boolean, effectiveTarget: String,
    onSave: (String) -> Unit,
    onTest: (TranslatorConfig) -> Unit,
    provider: TranslationProvider,
) {
    val keyState = remember(savedKey) { TextFieldState(savedKey) }
    val openWeb = rememberWebOpener()
    FormColumn {
        OutlinedButton(onClick = { openWeb("https://www.deepl.com/pro-api") }) {
            Text(stringResource(R.string.settings_translation_deepl_get_key))
        }
        OutlinedSecureTextField(
            state = keyState,
            label = { Text(stringResource(R.string.settings_translation_deepl_auth_key)) },
            modifier = Modifier.fillMaxWidth()
        )
        TestButton(enabled = !testRunning) {
            onTest(
                TranslatorConfig(
                    provider,
                    effectiveTarget,
                    deeplAuthKey = keyState.text.trim().toString()
                )
            )
        }
        Button(
            onClick = { onSave(keyState.text.trim().toString()) },
            enabled = keyState.text.isNotBlank()
        ) { Text(stringResource(R.string.settings_translation_save)) }
    }
}

@Composable
private fun MicrosoftForm(
    savedKey: String, savedRegion: String, testRunning: Boolean, effectiveTarget: String,
    onSave: (String, String) -> Unit,
    onTest: (TranslatorConfig) -> Unit,
    provider: TranslationProvider,
) {
    val keyState = remember(savedKey) { TextFieldState(savedKey) }
    var region by remember(savedRegion) { mutableStateOf(savedRegion) }
    val openWeb = rememberWebOpener()
    FormColumn {
        OutlinedButton(onClick = { openWeb("https://portal.azure.com/#create/Microsoft.CognitiveServicesTextTranslation") }) {
            Text(stringResource(R.string.settings_translation_microsoft_get_key))
        }
        OutlinedSecureTextField(
            state = keyState,
            label = { Text(stringResource(R.string.settings_translation_microsoft_key)) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = region,
            onValueChange = { region = it },
            label = { Text(stringResource(R.string.settings_translation_microsoft_region)) },
            placeholder = { Text("global") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        TestButton(enabled = !testRunning) {
            onTest(
                TranslatorConfig(
                    provider,
                    effectiveTarget,
                    microsoftKey = keyState.text.trim().toString(),
                    microsoftRegion = region.trim()
                )
            )
        }
        Button(
            onClick = { onSave(keyState.text.trim().toString(), region.trim()) },
            enabled = keyState.text.isNotBlank()
        ) { Text(stringResource(R.string.settings_translation_save)) }
    }
}

@Composable
private fun TargetLangRow(targetLang: String, onTargetLangChange: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    // 未设置(默认)按繁体显示与选中
    val selected = LanguageCatalog.findByCode(targetLang)?.code ?: "zh-TW"
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = true }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            stringResource(R.string.settings_translation_target),
            style = MaterialTheme.typography.bodyLarge
        )
        Box {
            Text(
                targetLangLabel(selected),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                LanguageCatalog.all.forEach { lang ->
                    SelectableDropdownItem(
                        label = targetLangLabel(lang.code),
                        selected = lang.code == selected,
                        onClick = { onTargetLangChange(lang.code); expanded = false }
                    )
                }
            }
        }
    }
}

@Composable
private fun targetLangLabel(code: String): String = when (code) {
    "zh-CN" -> stringResource(R.string.settings_translation_target_zh_cn)
    "zh-TW" -> stringResource(R.string.settings_translation_target_zh_tw)
    "en" -> stringResource(R.string.settings_translation_target_en)
    else -> code
}
