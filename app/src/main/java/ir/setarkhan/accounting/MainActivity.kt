package ir.setarkhan.accounting

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.activity.ComponentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.setarkhan.accounting.data.*
import kotlinx.coroutines.launch
import androidx.room.withTransaction



class MainActivity:ComponentActivity() {
 override fun onCreate(savedInstanceState:Bundle?) {
  super.onCreate(savedInstanceState)
  // Prevent screenshots, screen recording, and sensitive task-switcher previews.
  window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
  setContent { AuthGate { role -> AppScreen(DbProvider.get(this), role) { recreate() } } }
 }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun AppScreen(db:AppDb, role:AppRole, onRestore:()->Unit) {
 val scope= rememberCoroutineScope()
 val reader = remember(db) { AccountingReadRepository(db) }
 val writer = remember(db, role) { AuthorizedRepository(db, role) }
 val allTabs = listOf("خانه","واحدها","شارژ","دریافت","هزینه","فوق‌العاده","گردش حساب","صندوق و بانک","اصلاحات","گزارش‌ها","پشتیبان","مدیریت دسترسی")
 val visibleTabs = if (role == AppRole.MAIN_ADMIN) allTabs else listOf("خانه","واحدها","دریافت","هزینه","گردش حساب","گزارش‌ها","پشتیبان")
 val units by reader.observeUnits().collectAsState(initial=emptyList())
 var tab by remember { mutableStateOf("خانه") }
 LaunchedEffect(role) { if (tab !in visibleTabs) tab = "خانه" }
 var ledgerUnit by remember { mutableStateOf<UnitListRow?>(null) }
 var info by remember { mutableStateOf("ساختار مجتمع هنوز ایجاد نشده است.") }
 var month by remember { mutableStateOf("1405-10") }
 var fee by remember { mutableStateOf("") }
 var chosen by remember { mutableStateOf<UnitListRow?>(null) }
 var owner by remember { mutableStateOf("") }; var resident by remember { mutableStateOf("") }; var phone by remember { mutableStateOf("") }
 var receive by remember { mutableStateOf("") }; var method by remember { mutableStateOf("بانک") }; var receiveAccount by remember { mutableLongStateOf(2L) }
 var cost by remember { mutableStateOf("") }; var category by remember { mutableStateOf("تعمیرات و نگهداری") }; var note by remember { mutableStateOf("") }; var expenseAccount by remember { mutableLongStateOf(1L) }
 var clerk by remember { mutableStateOf("مدیر مالی") }
 MaterialTheme {
  Scaffold(topBar={CenterAlignedTopAppBar(title={Text("حسابداری مجتمع ستارخان",fontWeight=FontWeight.Bold)})}) { p ->
   Column(Modifier.padding(p).fillMaxSize()) {
    ScrollableTabRow(selectedTabIndex=visibleTabs.indexOf(tab).coerceAtLeast(0)) {
     visibleTabs.forEach { t -> Tab(selected=tab==t,onClick={tab=t},text={Text(t)}) }
    }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
     when(tab) {
      "خانه" -> {
       Text("داشبورد",style=MaterialTheme.typography.titleLarge)
       ElevatedCard { Column(Modifier.padding(16.dp)) { Text("واحدهای تعریف‌شده"); Text("${units.size} از ۱۹۲",style=MaterialTheme.typography.headlineMedium) } }
       if (role == AppRole.MAIN_ADMIN) Button(onClick={scope.launch { val n=AuthorizedRepository(db, role).write(ProtectedOperation.INITIALIZE_COMPLEX) { SeedData.create(db, role) }; info="ساختار آماده است: $n واحد، ۹ بلوک و ۲۲ راه‌پله." }},modifier=Modifier.fillMaxWidth()) { Text("ایجاد ساختار دقیق مجتمع") }
       Text(info)
       Text("گوشی‌ها پایگاه داده مستقل دارند. برای جلوگیری از تداخل، یک گوشی را مرجع ثبت قرار دهید و انتقال اطلاعات را از بخش پشتیبان انجام دهید.")
      }
      "واحدها" -> {
       Text("اطلاعات واحدها",style=MaterialTheme.typography.titleLarge)
       chosen?.let { u ->
        Text(u.code,fontWeight=FontWeight.Bold)
        OutlinedTextField(owner,{owner=it},label={Text("نام مالک")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(resident,{resident=it},label={Text("نام ساکن")},modifier=Modifier.fillMaxWidth())
        OutlinedTextField(phone,{phone=it},label={Text("شماره تماس")},modifier=Modifier.fillMaxWidth())
        Button(onClick={scope.launch { AuthorizedRepository(db, role).updateUnit(u.id, owner, resident, phone); chosen=null; info="اطلاعات واحد ذخیره شد." }},modifier=Modifier.fillMaxWidth()) { Text("ذخیره") }
        TextButton(onClick={chosen=null}) { Text("بازگشت به فهرست") }
       } ?: LazyColumn(Modifier.heightIn(max=520.dp)) {
        items(units) { u -> ListItem(headlineContent={Text(u.code)},supportingContent={Text("مالک: ${u.owner.ifBlank{"ثبت نشده"}} | ساکن: ${u.resident.ifBlank{"ثبت نشده"}}")},trailingContent={if (role == AppRole.MAIN_ADMIN) TextButton(onClick={chosen=u;owner=u.owner;resident=u.resident;phone=u.phone}){Text("ویرایش")}}); HorizontalDivider() }
       }
      }
      "شارژ" -> {
       Text("صدور شارژ ماهانه",style=MaterialTheme.typography.titleLarge)
       OutlinedTextField(month,{month=it},label={Text("ماه شمسی، مانند 1405-10")},modifier=Modifier.fillMaxWidth())
       OutlinedTextField(fee,{fee=it.filter(Char::isDigit)},label={Text("شارژ هر واحد (تومان)")},modifier=Modifier.fillMaxWidth())
       Button(onClick={scope.launch {
        val a=fee.toLongOrNull(); val rial=a?.let { FinancialRules.tryTomanToRial(it) }
        val totalToman=a?.let { try { Math.multiplyExact(it,192L) } catch (_: ArithmeticException) { null } }
        if(units.size!=192) info="ابتدا ساختار ۱۹۲ واحد را ایجاد کنید."
        else if(!month.matches(Regex("\\d{4}-\\d{2}"))||a==null||rial==null||totalToman==null) info="ماه یا مبلغ واردشده معتبر نیست یا از محدوده مجاز بیشتر است."
        else if(reader.countChargesForMonth(month)>0) info="برای این ماه قبلاً شارژ صادر شده است."
        else { AuthorizedRepository(db, role).issueMonthlyCharges(month, rial, units.map { it.id }); info="شارژ ماه $month برای ۱۹۲ واحد صادر شد؛ جمع $totalToman تومان." }
       }},modifier=Modifier.fillMaxWidth()) { Text("صدور شارژ برای همه واحدها") }
       Text(info)
      }
      "دریافت" -> {
       Text("ثبت دریافت",style=MaterialTheme.typography.titleLarge)
       Text("واحد انتخاب‌شده: ${chosen?.code ?: "انتخاب نشده"}")
       LazyColumn(Modifier.heightIn(max=230.dp)) { items(units) { u -> TextButton(onClick={chosen=u},modifier=Modifier.fillMaxWidth()){Text(u.code)} } }
       OutlinedTextField(receive,{receive=it.filter(Char::isDigit)},label={Text("مبلغ دریافتی (تومان)")},modifier=Modifier.fillMaxWidth())
       Text("محل دریافت وجه")
       Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        FilterChip(selected=receiveAccount==1L,onClick={receiveAccount=1L;method="نقدی"},label={Text("صندوق نقدی")})
        FilterChip(selected=receiveAccount==2L,onClick={receiveAccount=2L;method="بانکی"},label={Text("حساب بانکی")})
       }
       OutlinedTextField(clerk,{clerk=it},label={Text("ثبت‌کننده")},modifier=Modifier.fillMaxWidth())
       Button(onClick={scope.launch { val a=receive.toLongOrNull(); val rial=a?.let { FinancialRules.tryTomanToRial(it) }; val u=chosen
        if(u==null||a==null||rial==null) info="واحد و مبلغ معتبر را انتخاب کنید؛ مبلغ نباید صفر یا خارج از محدوده باشد."
        else {
         val credit = AuthorizedRepository(db, role).recordPayment(u.id, rial, method, clerk, receiveAccount, u.code)
         info=if(credit>0) "دریافت ${a} تومان برای ${u.code} ثبت شد. مبلغ ${credit/10} تومان به‌عنوان بستانکاری باقی ماند."
               else "دریافت ${a} تومان برای ${u.code} ثبت و به قدیمی‌ترین بدهی‌ها تخصیص یافت."
         receive=""
        }
       }},modifier=Modifier.fillMaxWidth()) { Text("ثبت دریافت") }
       Text(info)
      }
      "فوق‌العاده" -> { ExtraChargeScreen(writer,reader,units,role){ info=it } }
      "گردش حساب" -> { LedgerScreen(reader,writer,units,ledgerUnit,{ ledgerUnit=it }) }
      "هزینه" -> {
       Text("ثبت هزینه مجتمع",style=MaterialTheme.typography.titleLarge)
       OutlinedTextField(cost,{cost=it.filter(Char::isDigit)},label={Text("مبلغ هزینه (تومان)")},modifier=Modifier.fillMaxWidth())
       Text("پرداخت از محل")
       Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        FilterChip(selected=expenseAccount==1L,onClick={expenseAccount=1L},label={Text("صندوق نقدی")})
        FilterChip(selected=expenseAccount==2L,onClick={expenseAccount=2L},label={Text("حساب بانکی")})
       }
       OutlinedTextField(category,{category=it},label={Text("دسته هزینه")},modifier=Modifier.fillMaxWidth())
       OutlinedTextField(note,{note=it},label={Text("شرح هزینه")},modifier=Modifier.fillMaxWidth())
       OutlinedTextField(clerk,{clerk=it},label={Text("ثبت‌کننده")},modifier=Modifier.fillMaxWidth())
       Button(onClick={scope.launch { val a=cost.toLongOrNull(); val rial=a?.let { FinancialRules.tryTomanToRial(it) }
        if(a==null||rial==null||note.isBlank()) info="مبلغ معتبر و شرح هزینه را وارد کنید."
        else {
         val available=(reader.cashAccount(expenseAccount)?.openingBalanceRial ?: 0L)+reader.cashMovementBalance(expenseAccount)
         if(rial>available) info="موجودی حساب کافی نیست. موجودی فعلی: ${available/10} تومان. ابتدا دریافت یا انتقال وجه ثبت کنید."
         else { AuthorizedRepository(db, role).recordExpense(rial, expenseAccount, category, note, clerk); info="هزینه ${a} تومان از ${if(expenseAccount==1L) "صندوق" else "بانک"} پرداخت شد.";cost="";note="" }
        }
       }},modifier=Modifier.fillMaxWidth()) { Text("ثبت هزینه") }
       Text(info)
      }
      "صندوق و بانک" -> { CashBookScreen(writer,reader,clerk,role) { info=it } }
      "اصلاحات" -> { CorrectionsScreen(writer,reader,clerk,role) { info=it } }
      "گزارش‌ها" -> { ReportsScreen(remember(db) { AccountingReadRepository(db) }) }
      "پشتیبان" -> { BackupScreen(db, role, onRestore) }
      "مدیریت دسترسی" -> { if (role == AppRole.MAIN_ADMIN) AccessControlScreen(writer, reader, role) else Text("دسترسی غیرمجاز") }
     }
    }
   }
  }
 }
}




@Composable
private fun AuthGate(content: @Composable (AppRole) -> Unit) {
 val context = LocalContext.current
 val authScope = rememberCoroutineScope()
 var configured by remember { mutableStateOf(LocalAuth.isConfigured(context)) }
 var role by remember { mutableStateOf(AppRole.MAIN_ADMIN) }
 var pin by remember { mutableStateOf("") }
 var adminPin by remember { mutableStateOf("") }
 var financePin by remember { mutableStateOf("") }
 var error by remember { mutableStateOf("") }
 var loggedRole by remember { mutableStateOf<AppRole?>(null) }
 var lastActivity by remember { mutableLongStateOf(System.currentTimeMillis()) }
 var idleSeconds by remember { mutableIntStateOf(LoginSecurity.idleLockSeconds(context)) }

 // Any touch in the authenticated UI refreshes the inactivity deadline.
 LaunchedEffect(loggedRole, lastActivity, idleSeconds) {
  if (loggedRole != null) {
   val elapsed = System.currentTimeMillis() - lastActivity
   val remaining = idleSeconds * 1000L - elapsed
   if (remaining <= 0L) {
    loggedRole = null; pin = ""; error = "به‌دلیل عدم فعالیت، برنامه قفل شد. برای ادامه دوباره وارد شوید."
   } else kotlinx.coroutines.delay(remaining)
   if (loggedRole != null && System.currentTimeMillis() - lastActivity >= idleSeconds * 1000L) {
    loggedRole = null; pin = ""; error = "به‌دلیل عدم فعالیت، برنامه قفل شد. برای ادامه دوباره وارد شوید."
   }
  }
 }

 // Lock immediately when the activity leaves the foreground.
 DisposableEffect(context, loggedRole) {
  val activity = context as? ComponentActivity
  val observer = LifecycleEventObserver { _, event ->
   if (event == Lifecycle.Event.ON_STOP && loggedRole != null) {
    loggedRole = null; pin = ""; error = "برنامه به پس‌زمینه رفت و برای حفاظت از اطلاعات قفل شد."
   }
  }
  activity?.lifecycle?.addObserver(observer)
  onDispose { activity?.lifecycle?.removeObserver(observer) }
 }

 if (loggedRole != null) {
  Box(Modifier.fillMaxSize().pointerInput(loggedRole) {
   awaitPointerEventScope { while (true) { awaitPointerEvent(); lastActivity = System.currentTimeMillis() } }
  }) { content(loggedRole!!) }
  return
 }
 MaterialTheme {
  Column(Modifier.fillMaxSize().padding(22.dp), verticalArrangement=Arrangement.spacedBy(12.dp)) {
   Text("حسابداری مجتمع ستارخان", style=MaterialTheme.typography.headlineSmall)
   Text("ورود و حفاظت محلی برنامه")
   if (!configured) {
    Text("برای شروع، دو رمز جداگانه تعیین کنید. رمزها حداقل ۶ رقم باشند و در همین گوشی ذخیره می‌شوند.")
    OutlinedTextField(adminPin,{adminPin=it.filter(Char::isDigit).take(12)},label={Text("رمز مدیر اصلی")},modifier=Modifier.fillMaxWidth())
    OutlinedTextField(financePin,{financePin=it.filter(Char::isDigit).take(12)},label={Text("رمز مدیر مالی")},modifier=Modifier.fillMaxWidth())
    Button(onClick={
     try { require(adminPin != financePin) { "رمز مدیر اصلی و مدیر مالی باید متفاوت باشند." }; LocalAuth.setPin(context,AppRole.MAIN_ADMIN,adminPin.toCharArray()); LocalAuth.setPin(context,AppRole.FINANCE,financePin.toCharArray()); configured=true; error="رمزها ثبت شدند. اکنون وارد شوید."; adminPin=""; financePin="" }
     catch(e:Exception) { error=e.message ?: "ثبت رمز ناموفق بود." }
    }, modifier=Modifier.fillMaxWidth()) { Text("ثبت رمزها") }
   } else {
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
     FilterChip(selected=role==AppRole.MAIN_ADMIN,onClick={role=AppRole.MAIN_ADMIN;pin="";error=""},label={Text("مدیر اصلی")})
     FilterChip(selected=role==AppRole.FINANCE,onClick={role=AppRole.FINANCE;pin="";error=""},label={Text("مدیر مالی")})
    }
    OutlinedTextField(pin,{pin=it.filter(Char::isDigit).take(12)},label={Text("رمز ورود")},modifier=Modifier.fillMaxWidth())
    Button(onClick={
     when (val attempt = LoginSecurity.authenticate(context, role, pin.toCharArray())) {
      LoginAttempt.Success -> {
       authScope.launch { runCatching { AuthorizedRepository(DbProvider.get(context), role).logSuccessfulLogin(role.title) } }
       loggedRole=role; pin=""; error=""; lastActivity=System.currentTimeMillis(); idleSeconds=LoginSecurity.idleLockSeconds(context)
      }
      is LoginAttempt.Invalid -> {
       error="رمز صحیح نیست. تعداد فرصت باقی‌مانده: ${attempt.remaining}"; pin=""
       authScope.launch { runCatching { AuthorizedRepository(DbProvider.get(context), role).logAuthenticationFailure(role.title, false, attempt.remaining) } }
      }
      is LoginAttempt.Locked -> {
       error="ورود موقتاً قفل شده است. پس از ${((attempt.remainingMillis+999)/1000)} ثانیه دوباره تلاش کنید."; pin=""
       authScope.launch { runCatching { AuthorizedRepository(DbProvider.get(context), role).logAuthenticationFailure(role.title, true, 0) } }
      }
     }
    }, modifier=Modifier.fillMaxWidth()) { Text("ورود به نرم‌افزار") }
   }
   if(error.isNotBlank()) Text(error, color=MaterialTheme.colorScheme.error)
   Text("پس از ۵ ورود ناموفق، ورود همان نقش موقتاً مسدود می‌شود. مدت مسدودی در تلاش‌های بعدی افزایش می‌یابد.", style=MaterialTheme.typography.bodySmall)
   if (configured && role == AppRole.MAIN_ADMIN) {
    HorizontalDivider()
    Text("تنظیم قفل خودکار", style=MaterialTheme.typography.titleMedium)
    Text("زمان فعلی: ${idleSeconds / 60} دقیقه و ${idleSeconds % 60} ثانیه")
    Slider(value=idleSeconds.toFloat(), onValueChange={idleSeconds=it.toInt()}, valueRange=30f..600f, steps=18)
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
     TextButton(onClick={idleSeconds=120}) { Text("پیش‌فرض ۲ دقیقه") }
     Button(onClick={LoginSecurity.setIdleLockSeconds(context,idleSeconds);error="زمان قفل خودکار ذخیره شد."}) { Text("ذخیره تنظیم") }
    }
    Text("محدوده مجاز: ۳۰ ثانیه تا ۱۰ دقیقه. این تنظیم برای هر دو نقش در همین گوشی اعمال می‌شود.", style=MaterialTheme.typography.bodySmall)
   }
   Text("رمز ورود مدیر اصلی و مدیر مالی باید جداگانه و محرمانه نگهداری شوند.", style=MaterialTheme.typography.bodySmall)
  }
 }
}

@Composable
private fun AccessControlScreen(writer:AuthorizedRepository, reader:AccountingReadRepository, role:AppRole) {
 val context=LocalContext.current
 val scope=rememberCoroutineScope()
 var target by remember { mutableStateOf(AppRole.FINANCE) }
 var pin1 by remember { mutableStateOf("") }
 var pin2 by remember { mutableStateOf("") }
 var info by remember { mutableStateOf("مدیر اصلی می‌تواند رمز هر دو نقش را تغییر دهد.") }
 var logs by remember { mutableStateOf<List<AuditLog>>(emptyList()) }
 LaunchedEffect(Unit) { logs=reader.auditLogsForAuthentication() }
 Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
  Text("مدیریت دسترسی و سوابق ورود",style=MaterialTheme.typography.titleLarge)
  Text("نقش فعال: ${role.title}")
  Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
   FilterChip(selected=target==AppRole.MAIN_ADMIN,onClick={target=AppRole.MAIN_ADMIN},label={Text("رمز مدیر اصلی")})
   FilterChip(selected=target==AppRole.FINANCE,onClick={target=AppRole.FINANCE},label={Text("رمز مدیر مالی")})
  }
  OutlinedTextField(pin1,{pin1=it.filter(Char::isDigit).take(12)},label={Text("رمز جدید حداقل ۶ رقم")},modifier=Modifier.fillMaxWidth())
  OutlinedTextField(pin2,{pin2=it.filter(Char::isDigit).take(12)},label={Text("تکرار رمز جدید")},modifier=Modifier.fillMaxWidth())
  Button(onClick={
   try {
    AuthorizationService.requireAllowed(role, ProtectedOperation.CHANGE_ACCESS)
    require(pin1.length>=6 && pin1==pin2) { "رمزها باید یکسان و حداقل ۶ رقم باشند." }
    LocalAuth.setPin(context,target,pin1.toCharArray())
    info="رمز ${target.title} تغییر کرد."; pin1=""; pin2=""
    scope.launch { runCatching { writer.logAccessChange(target.title, role.title) }; logs=reader.auditLogsForAuthentication() }
   } catch(e:Exception) { info=e.message ?: "تغییر رمز ناموفق بود." }
  },modifier=Modifier.fillMaxWidth()) { Text("ثبت رمز جدید") }
  Text(info,color=MaterialTheme.colorScheme.primary)
  Text("آخرین رویدادهای ورود و تغییر رمز",style=MaterialTheme.typography.titleMedium)
  logs.forEach { log -> ListItem(headlineContent={Text("${log.action} — ${log.actor}")},supportingContent={Text("${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",java.util.Locale.ROOT).format(java.util.Date(log.occurredAt))} | ${log.reason}")}) }
  Text("سوابق ورود موفق، ورود ناموفق، قفل موقت و تغییر رمز در پایگاه داده محلی ثبت می‌شوند. رمز یا اطلاعات مشتق‌شده از آن در گزارش ثبت نمی‌شود. مدیر مالی امکان تغییر یا حذف این سوابق را ندارد.",style=MaterialTheme.typography.bodySmall)
 }
}

@Composable
private fun BackupScreen(db:AppDb, role:AppRole, onRestore:()->Unit) {
 val context=LocalContext.current
 var info by remember { mutableStateOf("برای انتقال اطلاعات، ابتدا از گوشی مرجع یک نسخه پشتیبان تهیه کنید.") }
 var password by remember { mutableStateOf("") }
 var confirm by remember { mutableStateOf("") }
 var dialogMode by remember { mutableStateOf("") }
 var selectedUri by remember { mutableStateOf<android.net.Uri?>(null) }
 var legacyApproved by remember { mutableStateOf(false) }
 var pendingExportPassword by remember { mutableStateOf<CharArray?>(null) }
 val exportLauncher= rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
  val secret=pendingExportPassword
  pendingExportPassword=null
  if(secret!=null) {
   try { if(uri!=null) { BackupManager.export(context,db,uri,secret); info="پشتیبان رمزنگاری‌شده AES-256-GCM ذخیره شد." } else info="ذخیره پشتیبان لغو شد." }
   catch(e:Exception) { info="تهیه پشتیبان ناموفق بود: ${e.message}" }
   finally { secret.fill('\u0000') }
  }
 }
 val importLauncher= rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
  if(uri!=null) { selectedUri=uri; password=""; legacyApproved=false; dialogMode=if(BackupManager.isLegacyZip(context,uri)) "legacy-warning" else "restore" }
 }
 Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
  Text("پشتیبان‌گیری و بازیابی",style=MaterialTheme.typography.titleLarge)
  Text("نقش فعال: ${role.title}")
  ElevatedCard { Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
   Text("تهیه نسخه پشتیبان رمزنگاری‌شده",style=MaterialTheme.typography.titleMedium)
   Text("کل فایل پایگاه داده با AES-256-GCM رمزنگاری می‌شود. گذرواژه پشتیبان مستقل از رمز ورود مدیران است؛ آن را در محل امن نگهداری کنید.")
   Button(onClick={password="";confirm="";dialogMode="export"},modifier=Modifier.fillMaxWidth()) { Text("تهیه پشتیبان") }
  } }
  ElevatedCard { Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
   Text("بازیابی نسخه پشتیبان",style=MaterialTheme.typography.titleMedium)
   Text("بازیابی، اطلاعات فعلی این گوشی را جایگزین می‌کند. فقط مدیر اصلی اجازه اجرای این عملیات را دارد. فایل‌های ZIP قدیمی فقط با تأیید جداگانه مدیر اصلی و پس از کنترل سلامت قابل بازیابی هستند.")
   Button(onClick={importLauncher.launch(arrayOf("application/octet-stream","application/zip"))},enabled=role==AppRole.MAIN_ADMIN,modifier=Modifier.fillMaxWidth()) { Text("انتخاب فایل و بازیابی") }
  } }
  Text(info)
  Text("برای انتقال بین دو گوشی: روی گوشی مرجع پشتیبان رمزنگاری‌شده بگیرید؛ فایل و گذرواژه را از دو مسیر امن جداگانه منتقل کنید؛ روی گوشی مقصد، مدیر اصلی بازیابی را انجام دهد. هرگز هر دو گوشی را هم‌زمان مرجع ثبت قرار ندهید.",style=MaterialTheme.typography.bodySmall)
 }
 if(dialogMode.isNotEmpty()) AlertDialog(
  onDismissRequest={dialogMode="";password="";confirm="";selectedUri=null},
  title={Text(when(dialogMode) { "export" -> "گذرواژه پشتیبان"; "legacy-warning" -> "هشدار امنیتی: پشتیبان قدیمی"; else -> "رمزگشایی پشتیبان" })},
  text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
   if(dialogMode=="legacy-warning") {
    Text("این فایل ZIP قدیمی و بدون رمزنگاری است. محتوای آن محرمانه نیست و ممکن است در زمان تهیه یا انتقال خوانده شده باشد. بازیابی، اطلاعات فعلی این گوشی را جایگزین می‌کند. فقط در صورتی ادامه دهید که منبع فایل را می‌شناسید و به آن اعتماد دارید.")
    Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
     Checkbox(checked=legacyApproved,onCheckedChange={legacyApproved=it})
     Text("هشدار را خواندم و به‌عنوان مدیر اصلی، جایگزینی اطلاعات فعلی را تأیید می‌کنم.")
    }
   } else {
    Text(if(dialogMode=="export") "گذرواژه‌ای حداقل ۱۲ نویسه‌ای شامل حروف و عدد تعیین کنید. این گذرواژه قابل بازیابی نیست." else "گذرواژه‌ای را وارد کنید که هنگام تهیه این پشتیبان تعیین شده است.")
   }
   if(dialogMode!="legacy-warning") OutlinedTextField(value=password,onValueChange={password=it},label={Text("گذرواژه")},visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation(),singleLine=true)
   if(dialogMode=="export") OutlinedTextField(value=confirm,onValueChange={confirm=it},label={Text("تکرار گذرواژه")},visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation(),singleLine=true)
  }},
  confirmButton={TextButton(onClick={
   try {
    when(dialogMode) {
     "legacy-warning" -> {
      AuthorizationService.requireAllowed(role,ProtectedOperation.RESTORE_BACKUP)
      require(role==AppRole.MAIN_ADMIN && legacyApproved) { "برای بازیابی پشتیبان قدیمی، تأیید صریح مدیر اصلی لازم است." }
      BackupManager.restoreLegacy(context,db,selectedUri ?: error("فایل انتخاب نشده است."),true)
      info="بازیابی پشتیبان قدیمی پس از تأیید مدیر اصلی و کنترل SHA-256 انجام شد. توصیه می‌شود فوراً پشتیبان رمزنگاری‌شده جدید تهیه کنید."
      dialogMode=""; selectedUri=null; legacyApproved=false; onRestore()
     }
     "export" -> {
      require(password.length>=12 && password.any(Char::isLetter) && password.any(Char::isDigit)) { "گذرواژه باید حداقل ۱۲ نویسه و شامل حروف و عدد باشد." }
      require(password==confirm) { "تکرار گذرواژه یکسان نیست." }
      pendingExportPassword=password.toCharArray()
      dialogMode=""
      exportLauncher.launch("Setarkhan_Backup_${System.currentTimeMillis()}.stkh")
     }
     else -> {
      require(password.length>=12 && password.any(Char::isLetter) && password.any(Char::isDigit)) { "گذرواژه باید حداقل ۱۲ نویسه و شامل حروف و عدد باشد." }
      AuthorizationService.requireAllowed(role,ProtectedOperation.RESTORE_BACKUP)
      val secret=password.toCharArray()
      try {
       BackupManager.restore(context,db,selectedUri ?: error("فایل انتخاب نشده است."),secret)
       info="بازیابی پشتیبان رمزنگاری‌شده انجام شد."; dialogMode=""; selectedUri=null; onRestore()
      } finally { secret.fill('\u0000') }
     }
    }
   } catch(e:Exception) { info=e.message ?: "عملیات ناموفق بود." }
   finally { password=""; confirm="" }
  }) { Text(when(dialogMode) { "export" -> "ادامه و انتخاب محل ذخیره"; "legacy-warning" -> "تأیید و بازیابی فایل قدیمی"; else -> "رمزگشایی و بازیابی" }) }},
  dismissButton={TextButton(onClick={dialogMode="";password="";confirm="";selectedUri=null}) { Text("انصراف") }}
 )
}

@Composable
private fun CashBookScreen(writer:AuthorizedRepository, reader:AccountingReadRepository, clerk:String, role:AppRole, onInfo:(String)->Unit) {
 val scope= rememberCoroutineScope()
 var refresh by remember { mutableIntStateOf(0) }
 var amount by remember { mutableStateOf("") }
 var from by remember { mutableLongStateOf(1L) }
 var to by remember { mutableLongStateOf(2L) }
 var note by remember { mutableStateOf("") }
 var openingCash by remember { mutableStateOf("") }
 var openingBank by remember { mutableStateOf("") }
 var accounts by remember { mutableStateOf<List<CashAccount>>(emptyList()) }
 var transactions by remember { mutableStateOf<List<CashTransaction>>(emptyList()) }
 var balances by remember { mutableStateOf<Map<Long,Long>>(emptyMap()) }
 LaunchedEffect(refresh) {
  accounts=reader.allCashAccounts(); transactions=reader.allCashTransactions().filter { it.voidedAt==null }
  openingCash=((accounts.firstOrNull { it.id==1L }?.openingBalanceRial ?: 0L)/10).toString()
  openingBank=((accounts.firstOrNull { it.id==2L }?.openingBalanceRial ?: 0L)/10).toString()
  balances=accounts.associate { it.id to (it.openingBalanceRial+reader.cashMovementBalance(it.id)) }
 }
 Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
  Text("صندوق و بانک",style=MaterialTheme.typography.titleLarge)
  accounts.forEach { a -> ElevatedCard { Column(Modifier.fillMaxWidth().padding(14.dp)) {
   Text(a.name,fontWeight=FontWeight.Bold)
   Text("موجودی: ${(balances[a.id] ?: 0L)/10} تومان",style=MaterialTheme.typography.titleMedium)
  } } }
  ElevatedCard { Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement=Arrangement.spacedBy(8.dp)) {
   Text("ثبت مانده افتتاحیه",style=MaterialTheme.typography.titleMedium)
   Text("موجودی واقعی صندوق و بانک را در روز شروع ثبت کنید. این مبالغ فقط تا پیش از ثبت هرگونه گردش در همان حساب قابل تغییر هستند.",style=MaterialTheme.typography.bodySmall)
   OutlinedTextField(openingCash,{openingCash=it.filter(Char::isDigit)},label={Text("مانده افتتاحیه صندوق (تومان)")},modifier=Modifier.fillMaxWidth())
   OutlinedTextField(openingBank,{openingBank=it.filter(Char::isDigit)},label={Text("مانده افتتاحیه بانک (تومان)")},modifier=Modifier.fillMaxWidth())
   Button(onClick={scope.launch {
    val c=openingCash.toLongOrNull(); val b=openingBank.toLongOrNull()
    val cashRial=c?.let { FinancialRules.tryTomanToRial(it, allowZero=true) }; val bankRial=b?.let { FinancialRules.tryTomanToRial(it, allowZero=true) }
    if(c==null||b==null||cashRial==null||bankRial==null) onInfo("مانده افتتاحیه باید عدد صحیح غیرمنفی و در محدوده مجاز باشد.")
    else {
     runCatching { writer.setOpeningBalances(cashRial, bankRial) }
      .onSuccess { refresh++; onInfo("مانده افتتاحیه صندوق و بانک ذخیره شد.") }
      .onFailure { onInfo(it.message ?: "ثبت مانده افتتاحیه انجام نشد.") }
    }
   }},modifier=Modifier.fillMaxWidth()) { Text("ذخیره مانده افتتاحیه") }
  } }
  val totalBalance=balances.values.sum()
  val totalIncome=transactions.filter { it.type=="INCOME" }.sumOf { it.amountRial }
  val totalExpense=transactions.filter { it.type=="EXPENSE" }.sumOf { it.amountRial }
  ElevatedCard { Column(Modifier.padding(14.dp), verticalArrangement=Arrangement.spacedBy(4.dp)) {
   Text("خلاصه صندوق و بانک",style=MaterialTheme.typography.titleMedium)
   Text("مجموع موجودی فعلی: ${totalBalance/10} تومان",fontWeight=FontWeight.Bold)
   Text("دریافت‌های ثبت‌شده: ${totalIncome/10} تومان")
   Text("پرداخت هزینه‌ها: ${totalExpense/10} تومان")
  } }
  Text("انتقال وجه بین صندوق و بانک",style=MaterialTheme.typography.titleMedium)
  Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
   FilterChip(selected=from==1L,onClick={from=1L;to=2L},label={Text("از صندوق")})
   FilterChip(selected=from==2L,onClick={from=2L;to=1L},label={Text("از بانک")})
  }
  OutlinedTextField(amount,{amount=it.filter(Char::isDigit)},label={Text("مبلغ انتقال (تومان)")},modifier=Modifier.fillMaxWidth())
  OutlinedTextField(note,{note=it},label={Text("شرح انتقال")},modifier=Modifier.fillMaxWidth())
  Button(onClick={scope.launch {
   val a=amount.toLongOrNull(); val rial=a?.let { FinancialRules.tryTomanToRial(it) }; val available=balances[from] ?: 0L
   if(a==null||rial==null) onInfo("مبلغ انتقال معتبر نیست یا از محدوده مجاز بیشتر است.")
   else if(rial>available) onInfo("موجودی حساب مبدأ کافی نیست.")
   else {
    runCatching { writer.transferBetweenAccounts(from, to, rial, note, clerk) }
     .onSuccess { amount="";note="";refresh++;onInfo("انتقال ${a} تومان با موفقیت ثبت شد.") }
     .onFailure { onInfo(it.message ?: "ثبت انتقال انجام نشد.") }
   }
  }},modifier=Modifier.fillMaxWidth()) { Text("ثبت انتقال") }
  Text("گردش حساب‌ها",style=MaterialTheme.typography.titleMedium)
  if(transactions.isEmpty()) Text("هنوز گردش مالی ثبت نشده است.")
  transactions.forEach { t ->
   val account=accounts.firstOrNull { it.id==t.accountId }?.name ?: "حساب"
   val label=when(t.type) { "INCOME"->"دریافت"; "EXPENSE"->"پرداخت هزینه"; "TRANSFER_IN"->"انتقال دریافتی"; else->"انتقال ارسالی" }
   ListItem(headlineContent={Text("$label - $account")},supportingContent={Text("${t.category} | ${t.note}")},trailingContent={Text("${if(t.type=="INCOME"||t.type=="TRANSFER_IN") "+" else "-"}${t.amountRial/10} تومان")})
   HorizontalDivider()
  }
  Text("انتقال بین حساب‌ها در مجموع موجودی صندوق و بانک اثری ندارد. مبالغ در پایگاه داده به ریال و در صفحه به تومان نمایش داده می‌شوند.",style=MaterialTheme.typography.bodySmall)
 }
}

internal data class LedgerLine(val date:Long,val title:String,val debit:Long,val credit:Long)

@Composable
private fun LedgerScreen(reader:AccountingReadRepository, writer:AuthorizedRepository, units:List<UnitListRow>, selected:UnitListRow?, onSelect:(UnitListRow?)->Unit) {
 val scope= rememberCoroutineScope()
 val context = androidx.compose.ui.platform.LocalContext.current
 var lines by remember { mutableStateOf<List<LedgerLine>>(emptyList()) }
 var loading by remember { mutableStateOf(false) }
 var loadedId by remember { mutableStateOf<Long?>(null) }
 val debit=lines.sumOf { it.debit }; val credit=lines.sumOf { it.credit }; val balance=debit-credit
 val pdfLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
  val unit = selected
  if (uri != null && unit != null && loadedId == unit.id) scope.launch {
   try { UnitStatementExport.writePdf(context, uri, unit, lines, debit, credit, balance); writer.recordUnitStatementExport(unit.id, unit.code, "PDF", balance); }
   catch (e: Exception) { android.widget.Toast.makeText(context, "خطا در ذخیره PDF: ${e.message}", android.widget.Toast.LENGTH_LONG).show() }
  }
 }
 val csvLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.CreateDocument("text/csv")) { uri ->
  val unit = selected
  if (uri != null && unit != null && loadedId == unit.id) scope.launch {
   try { UnitStatementExport.writeCsv(context, uri, unit, lines, debit, credit, balance); writer.recordUnitStatementExport(unit.id, unit.code, "CSV", balance); }
   catch (e: Exception) { android.widget.Toast.makeText(context, "خطا در ذخیره CSV: ${e.message}", android.widget.Toast.LENGTH_LONG).show() }
  }
 }
 Column(verticalArrangement=Arrangement.spacedBy(9.dp)) {
  Text("گردش حساب واحد",style=MaterialTheme.typography.titleLarge)
  Text("یک واحد را انتخاب کنید تا شارژ ماهانه، هزینه فوق‌العاده و دریافت‌های آن نمایش داده شود.")
  LazyColumn(Modifier.heightIn(max=220.dp)) {
   items(units) { u ->
    ListItem(headlineContent={Text(u.code)},supportingContent={Text("${u.owner.ifBlank { "مالک ثبت نشده" }} | ${u.resident.ifBlank { "ساکن ثبت نشده" }}")},trailingContent={RadioButton(selected=selected?.id==u.id,onClick={onSelect(u)})},modifier=Modifier.fillMaxWidth())
    HorizontalDivider()
   }
  }
  Button(enabled=selected!=null&&!loading,onClick={
   val u=selected ?: return@Button
   scope.launch {
    loading=true
    val charges=reader.chargesForUnit(u.id).map { LedgerLine(it.createdAt,"شارژ ماهانه ${it.month}",it.amountRial,0) }
    val extras=reader.extraAllocationsForUnit(u.id).map { LedgerLine(it.assessmentDate,"هزینه فوق‌العاده: ${it.assessmentTitle}",it.amountRial,0) }
    val payments=reader.paymentsForUnit(u.id).filter { it.voidedAt==null }.map { LedgerLine(it.paidAt,"دریافت (${it.method})",0,it.amountRial) }
    val statement = UnitStatementRules.build((charges+extras+payments).map {
     UnitStatementRules.Entry(it.date, it.title, it.debit, it.credit)
    })
    lines=statement.entries.map { LedgerLine(it.dateMillis, it.description, it.debitRial, it.creditRial) }
    loadedId=u.id
    loading=false
   }
  },modifier=Modifier.fillMaxWidth()) { Text(if(loading) "در حال دریافت اطلاعات..." else "نمایش گردش حساب") }
  if(selected!=null && loadedId==selected.id) {
   ElevatedCard { Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
    Text(selected.code,fontWeight=FontWeight.Bold)
    Text("مالک: ${selected.owner.ifBlank { "ثبت نشده" }} | ساکن: ${selected.resident.ifBlank { "ثبت نشده" }}")
    Text("جمع بدهی‌ها: ${debit/10} تومان")
    Text("جمع پرداخت‌ها: ${credit/10} تومان")
    Text("وضعیت حساب: ${UnitStatementRules.status(balance)}")
    Text(if(balance>0) "مانده بدهی: ${balance/10} تومان" else if(balance<0) "بستانکاری: ${-balance/10} تومان" else "مانده حساب صفر است.")
   } }
   Row(horizontalArrangement=Arrangement.spacedBy(8.dp), modifier=Modifier.fillMaxWidth()) {
    Button(onClick={ pdfLauncher.launch("صورت_حساب_${selected.code}.pdf") }, modifier=Modifier.weight(1f)) { Text("خروجی PDF") }
    OutlinedButton(onClick={ csvLauncher.launch("صورت_حساب_${selected.code}.csv") }, modifier=Modifier.weight(1f)) { Text("خروجی Excel/CSV") }
   }
   Text("ریز تراکنش‌ها",style=MaterialTheme.typography.titleMedium)
   if(lines.isEmpty()) Text("برای این واحد هنوز تراکنشی ثبت نشده است.")
   lines.forEach { line ->
    ListItem(headlineContent={Text(line.title)},supportingContent={Text(java.text.SimpleDateFormat("yyyy/MM/dd HH:mm",java.util.Locale.US).format(java.util.Date(line.date)))},trailingContent={Column(horizontalAlignment=androidx.compose.ui.Alignment.End) {
     if(line.debit>0) Text("بدهکار ${line.debit/10} تومان")
     if(line.credit>0) Text("بستانکار ${line.credit/10} تومان")
    }})
    HorizontalDivider()
   }
   Text("تخصیص دریافت‌ها به بدهی‌های قدیمی‌تر در زمان ثبت انجام می‌شود. پرداخت مازاد به‌عنوان بستانکاری محاسبه می‌شود. جزئیات تخصیص در جدول تخصیص پرداخت‌ها نگهداری می‌شود.",style=MaterialTheme.typography.bodySmall)
  }
 }
}

@Composable
private fun ExtraChargeScreen(writer:AuthorizedRepository, reader:AccountingReadRepository, units:List<UnitListRow>, role:AppRole, onInfo:(String)->Unit) {
 val scope= rememberCoroutineScope()
 var title by remember { mutableStateOf("") }
 var method by remember { mutableStateOf("مساوی") }
 var total by remember { mutableStateOf("") }
 var note by remember { mutableStateOf("") }
 var clerk by remember { mutableStateOf("مدیر مالی") }
 val allocations= remember { mutableStateMapOf<Long,String>() }
 Column(verticalArrangement=Arrangement.spacedBy(9.dp)) {
  Text("صدور هزینه فوق‌العاده",style=MaterialTheme.typography.titleLarge)
  Text("روش تقسیم را انتخاب کنید. هزینه فوق‌العاده از شارژ ماهانه جدا ثبت می‌شود.")
  OutlinedTextField(title,{title=it},label={Text("عنوان هزینه (مثلاً تعمیر آسانسور)")},modifier=Modifier.fillMaxWidth())
  Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
   FilterChip(selected=method=="مساوی",onClick={method="مساوی"},label={Text("تقسیم مساوی")})
   FilterChip(selected=method=="اختصاصی",onClick={method="اختصاصی"},label={Text("مبلغ اختصاصی هر واحد")})
  }
  if(method=="مساوی") {
   OutlinedTextField(total,{total=it.filter(Char::isDigit)},label={Text("کل مبلغ هزینه (تومان)")},modifier=Modifier.fillMaxWidth())
   Text("مبلغ به‌طور مساوی بین ${units.size} واحد تقسیم می‌شود؛ باقیمانده ریالی به ترتیب به واحدهای ابتدایی اختصاص می‌یابد.")
  } else {
   Text("مبلغ هر واحد را به تومان وارد کنید. برای واحدهایی که سهمی ندارند عدد صفر بگذارید.")
   LazyColumn(Modifier.heightIn(max=360.dp)) {
    items(units) { u ->
     Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
      Text(u.code,modifier=Modifier.weight(1f))
      OutlinedTextField(value=allocations[u.id] ?: "",onValueChange={allocations[u.id]=it.filter(Char::isDigit)},label={Text("تومان")},modifier=Modifier.weight(1f),singleLine=true)
     }
    }
   }
  }
  OutlinedTextField(note,{note=it},label={Text("توضیحات / شماره مصوبه")},modifier=Modifier.fillMaxWidth())
  OutlinedTextField(clerk,{clerk=it},label={Text("ثبت‌کننده")},modifier=Modifier.fillMaxWidth())
  Button(onClick={scope.launch {
   if(units.size!=192) { onInfo("ابتدا ساختار ۱۹۲ واحد را ایجاد کنید."); return@launch }
   if(title.isBlank()||note.isBlank()) { onInfo("عنوان و توضیحات هزینه را وارد کنید."); return@launch }
   val amounts:List<Pair<Long,Long>>
   if(method=="مساوی") {
    val a=total.toLongOrNull()
    if(a==null||a<=0) { onInfo("مبلغ کل معتبر نیست."); return@launch }
    val totalRial = try { FinancialRules.tomanToRial(a) } catch (_: Exception) { onInfo("مبلغ کل خارج از محدوده مجاز است."); return@launch }
    amounts=try { FinancialRules.equalShares(totalRial, units.map { it.id }).entries.map { it.key to it.value } }
      catch (e: Exception) { onInfo(e.message ?: "تقسیم مساوی نامعتبر است."); return@launch }
   } else {
    if(allocations.size!=192 || units.any { allocations[it.id].isNullOrBlank() }) { onInfo("برای تمام ۱۹۲ واحد مبلغ وارد کنید؛ در صورت نداشتن سهم، صفر بنویسید."); return@launch }
    val parsed = mutableMapOf<Long,Long>()
    for (u in units) {
     val toman = allocations[u.id]?.toLongOrNull()
     if (toman == null || toman < 0L) { onInfo("مبلغ اختصاصی یکی از واحدها معتبر نیست."); return@launch }
     val rial = try { Math.multiplyExact(toman, 10L) } catch (_: Exception) { onInfo("یکی از مبالغ خارج از محدوده مجاز است."); return@launch }
     parsed[u.id] = rial
    }
    amounts=try { FinancialRules.validateCustomShares(units.map { it.id }, parsed).entries.map { it.key to it.value } }
      catch (e: Exception) { onInfo(e.message ?: "مبالغ اختصاصی معتبر نیستند."); return@launch }
   }
   val sum=try { amounts.fold(0L) { acc, item -> Math.addExact(acc, item.second) } }
     catch (_: Exception) { onInfo("جمع مبالغ خارج از محدوده مجاز است."); return@launch }
   writer.issueExtraAssessment(title, method, sum, note, clerk, amounts)
   onInfo("هزینه فوق‌العاده «$title» برای ۱۹۲ واحد ثبت شد. جمع سهم‌ها: ${sum/10} تومان.")
   title="";total="";note="";allocations.clear()
  }},modifier=Modifier.fillMaxWidth()) { Text("ثبت و صدور هزینه فوق‌العاده") }
 }
}
