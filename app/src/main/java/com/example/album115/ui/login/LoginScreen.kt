
package com.example.album115.ui.login

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.album115.data.prefs.BackendType

/**
 * 登录页：参考阿里云盘简洁风格。
 * 支持选择后端(115开放平台 / OpenList)，填写 Access Token + Refresh Token 登录。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LoginScreen(
    vm: LoginViewModel,
    onLoggedIn: () -> Unit
) {
    val state by vm.state.collectAsState()

    LaunchedEffect(state.success) {
        if (state.success) onLoggedIn()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("登录 115 相册", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Spacer(Modifier.height(12.dp))
            Text(
                "连接你的云盘，安全浏览相册",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                "支持 115 开放平台与 OpenList(Alist)。填写 Access Token 与 Refresh Token 即可登录。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // 后端类型选择
            Text("网盘类型", style = MaterialTheme.typography.titleMedium)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                BackendType.entries.forEachIndexed { index, type ->
                    SegmentedButton(
                        selected = state.backendType == type,
                        onClick = { vm.setType(type) },
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = BackendType.entries.size)
                    ) {
                        Text(if (type == BackendType.ALI115) "115 开放平台" else "OpenList")
                    }
                }
            }

            // OpenList 服务地址
            if (state.backendType == BackendType.OPENLIST) {
                OutlinedTextField(
                    value = state.baseUrl,
                    onValueChange = vm::setBaseUrl,
                    label = { Text("服务地址 (https://…)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedTextField(
                value = state.accessToken,
                onValueChange = vm::setAccessToken,
                label = { Text("Access Token") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = state.refreshToken,
                onValueChange = vm::setRefreshToken,
                label = { Text("Refresh Token (可选)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = vm::login,
                enabled = !state.loading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                if (state.loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(Modifier.width(10.dp))
                    Text("正在验证…")
                } else {
                    Text("登录", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
