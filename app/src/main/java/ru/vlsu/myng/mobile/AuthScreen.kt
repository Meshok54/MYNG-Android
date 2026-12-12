package ru.vlsu.myng.mobile

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AuthScreen(viewModel: AuthViewModel, onClose: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var registering by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var username by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    val focus = LocalFocusManager.current
    LaunchedEffect(state.registeredEmail) {
        state.registeredEmail?.let {
            email = it
            password = ""
            confirmation = ""
            registering = false
        }
    }
    LaunchedEffect(state.account) {
        if (state.account != null) password = ""
    }
    BackHandler(onBack = onClose)

    Scaffold(topBar = {
        TopAppBar(
            title = { Text(if (registering) "Регистрация" else "Профиль") },
            navigationIcon = { TextButton(onClick = onClose) { Text("‹ Каталог") } },
        )
    }) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (registering) {
                    OutlinedTextField(username, { username = it }, Modifier.fillMaxWidth(),
                        label = { Text("Имя пользователя") }, singleLine = true, enabled = !state.loading)
                }
                OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(),
                    label = { Text(if (registering) "Электронная почта" else "Ник или электронная почта") },
                    singleLine = true, enabled = !state.loading,
                    keyboardOptions = KeyboardOptions(keyboardType = if (registering) KeyboardType.Email else KeyboardType.Text))
                PasswordField(password, { password = it }, "Пароль", !state.loading,
                    if (registering) "От 8 символов" else null)
                if (registering) {
                    PasswordField(confirmation, { confirmation = it }, "Повторите пароль", !state.loading)
                }
                if (state.registeredEmail != null) Text("Аккаунт создан. Войдите с новым паролем.")
                state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                val canSubmit = !state.loading && email.isNotBlank() && password.isNotBlank() &&
                    (!registering || (username.isNotBlank() && confirmation.isNotBlank()))
                Button(enabled = canSubmit, onClick = {
                    focus.clearFocus()
                    if (registering) viewModel.register(username, email, password, confirmation)
                    else viewModel.login(email, password)
                }) { Text(if (registering) "Создать аккаунт" else "Войти") }
                TextButton(enabled = !state.loading, onClick = {
                    focus.clearFocus()
                    viewModel.clearMessage()
                    registering = !registering
                    password = ""
                    confirmation = ""
                }) { Text(if (registering) "Уже есть аккаунт" else "Зарегистрироваться") }
            }
            if (state.loading) CircularProgressIndicator(Modifier.align(Alignment.BottomCenter).padding(24.dp))
        }
    }
}

@Composable
private fun PasswordField(
    value: String,
    update: (String) -> Unit,
    label: String,
    enabled: Boolean,
    hint: String? = null,
) {
    OutlinedTextField(value, update, Modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = true, enabled = enabled,
        supportingText = hint?.let { { Text(it) } },
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
}
