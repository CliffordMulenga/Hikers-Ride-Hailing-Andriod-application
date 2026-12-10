package com.example.auth

import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.R
import com.example.domain.ZambiaFormatters
import com.example.ui.theme.DesignBrandBlack
import com.example.ui.theme.DesignBrandInk
import com.example.ui.theme.DesignBrandNavy
import com.example.ui.theme.DesignErrorContainer
import com.example.ui.theme.DesignInputBorder
import com.example.ui.theme.DesignOnErrorContainer
import com.example.ui.theme.DesignPlaceholderGray
import com.example.ui.theme.DesignWhite
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.PoppinsFontFamily

@Composable
fun AuthScreen(
    autoSignInOnLaunch: Boolean = true,
    onAuthSuccess: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var phoneDigits by remember { mutableStateOf("") }
    var countryMenuExpanded by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    val invalidPhoneMsg = stringResource(R.string.get_started_invalid_phone)

    val activity = context as? ComponentActivity
    DisposableEffect(activity) {
        activity?.enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(
                AndroidColor.TRANSPARENT,
                AndroidColor.TRANSPARENT
            )
        )
        onDispose {
            activity?.enableEdgeToEdge()
        }
    }

    LaunchedEffect(autoSignInOnLaunch) {
        if (autoSignInOnLaunch) {
            GoogleAuthManager.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                onAuthSuccess = onAuthSuccess,
                onUnauthenticated = {},
                scope = scope
            )
        }
    }

    fun launchGoogleSignIn() {
        focusManager.clearFocus()
        errorMessage = null
        isLoading = true
        GoogleAuthManager.onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isLoading = false
                onAuthSuccess()
            },
            onAuthError = { msg ->
                isLoading = false
                errorMessage = msg
            },
            scope = scope,
            onAuthCancelled = {
                isLoading = false
            }
        )
    }

    fun onGetStartedSubmit() {
        val raw = phoneDigits.trim()
        if (raw.isNotEmpty()) {
            val candidate = if (raw.startsWith("+") || raw.startsWith("0") || raw.startsWith("260")) {
                raw
            } else {
                "+260$raw"
            }
            if (ZambiaFormatters.normalizeZambianPhone(candidate) == null) {
                errorMessage = invalidPhoneMsg
                return
            }
        }
        launchGoogleSignIn()
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(DesignWhite)
            .imePadding()
            .testTag("get_started_screen")
    ) {
        val heroCarWidth = (maxWidth * 0.50f).coerceIn(160.dp, 224.dp)
        val archEdgeHeight = (maxHeight * 0.30f).coerceIn(200.dp, 310.dp)
        val archCenterDepth = (maxHeight * 0.40f).coerceIn(270.dp, 405.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top curved midnight navy backdrop + overhanging top-down car asset
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(archCenterDepth)
                ) {
                    val edgeY = archEdgeHeight.toPx()
                    val centerY = size.height
                    val curveControlY = centerY + (centerY - edgeY) * 0.55f
                    val archPath = Path().apply {
                        moveTo(0f, 0f)
                        lineTo(size.width, 0f)
                        lineTo(size.width, edgeY)
                        quadraticTo(
                            size.width / 2f,
                            curveControlY,
                            0f,
                            edgeY
                        )
                        close()
                    }
                    drawPath(path = archPath, color = DesignBrandNavy)
                }

                Image(
                    painter = painterResource(id = R.drawable.img_get_started_car),
                    contentDescription = stringResource(R.string.cd_get_started_car),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(top = 16.dp)
                        .widthIn(max = heroCarWidth)
                        .fillMaxWidth()
                        .aspectRatio(220f / 449f)
                        .testTag("get_started_car_image")
                )
            }

            Column(
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(28.dp))

                Text(
                    text = buildAnnotatedString {
                        withStyle(
                            SpanStyle(
                                fontFamily = PoppinsFontFamily,
                                fontWeight = FontWeight.Normal,
                                color = DesignBrandInk
                            )
                        ) {
                            append(stringResource(R.string.get_started_welcome_prefix))
                        }
                        withStyle(
                            SpanStyle(
                                fontFamily = PoppinsFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = DesignBrandInk
                            )
                        ) {
                            append(stringResource(R.string.app_name))
                        }
                    },
                    fontSize = 30.sp,
                    lineHeight = 38.sp,
                    letterSpacing = (-0.25).sp,
                    modifier = Modifier.testTag("get_started_heading")
                )

                Spacer(modifier = Modifier.height(28.dp))

                Surface(
                    shape = RoundedCornerShape(50),
                    color = DesignWhite,
                    border = BorderStroke(1.dp, DesignInputBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .testTag("get_started_phone_field")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box {
                            Row(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clickable(enabled = !isLoading) {
                                        countryMenuExpanded = true
                                    }
                                    .padding(horizontal = 4.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    painter = painterResource(id = R.drawable.ic_symbol_arrow_drop_down),
                                    contentDescription = stringResource(R.string.cd_select_country_code),
                                    tint = DesignBrandInk,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = stringResource(R.string.get_started_country_code),
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 17.sp,
                                    color = DesignBrandInk
                                )
                            }

                            DropdownMenu(
                                expanded = countryMenuExpanded,
                                onDismissRequest = { countryMenuExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = stringResource(R.string.get_started_country_zambia),
                                            fontFamily = InterFontFamily,
                                            color = DesignBrandInk
                                        )
                                    },
                                    trailingIcon = {
                                        Icon(
                                            painter = painterResource(id = R.drawable.ic_symbol_check),
                                            contentDescription = null,
                                            tint = DesignBrandInk,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    },
                                    onClick = { countryMenuExpanded = false }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (phoneDigits.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.get_started_phone_placeholder),
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 17.sp,
                                    color = DesignPlaceholderGray
                                )
                            }
                            BasicTextField(
                                value = phoneDigits,
                                onValueChange = { next ->
                                    if (next.length <= 15) {
                                        phoneDigits = next
                                        if (errorMessage != null) errorMessage = null
                                    }
                                },
                                singleLine = true,
                                enabled = !isLoading,
                                textStyle = TextStyle(
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = 17.sp,
                                    color = DesignBrandInk
                                ),
                                cursorBrush = SolidColor(DesignBrandInk),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Phone,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { onGetStartedSubmit() }
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("get_started_phone_input")
                            )
                        }
                    }
                }

                if (errorMessage != null) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Card(
                        colors = CardDefaults.cardColors(containerColor = DesignErrorContainer),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                painter = painterResource(id = R.drawable.ic_symbol_error),
                                contentDescription = null,
                                tint = DesignOnErrorContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = errorMessage ?: "",
                                fontFamily = InterFontFamily,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                color = DesignOnErrorContainer
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = { onGetStartedSubmit() },
                    enabled = !isLoading,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DesignBrandBlack,
                        contentColor = DesignWhite,
                        disabledContainerColor = DesignBrandBlack.copy(alpha = 0.7f),
                        disabledContentColor = DesignWhite
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .testTag("get_started_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            color = DesignWhite,
                            strokeWidth = 2.5.dp
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.get_started_cta),
                            fontFamily = PoppinsFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 17.sp,
                            color = DesignWhite
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = stringResource(R.string.get_started_or),
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 14.sp,
                    color = DesignBrandInk
                )

                Spacer(modifier = Modifier.height(12.dp))

                IconButton(
                    onClick = { launchGoogleSignIn() },
                    enabled = !isLoading,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("google_sign_in_button")
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_social_google),
                        contentDescription = stringResource(R.string.sign_in_with_google),
                        modifier = Modifier.size(44.dp)
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
