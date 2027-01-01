package ir.setarkhan.accounting.data

import android.content.Context
import androidx.room.*
import androidx.room.withTransaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory
import kotlinx.coroutines.flow.Flow

@Entity(tableName="blocks")
data class Block(@PrimaryKey(autoGenerate=true) val id:Long=0, val number:Int)
@Entity(tableName="stairs")
data class Stair(@PrimaryKey(autoGenerate=true) val id:Long=0, val blockId:Long, val number:Int, val unitsCount:Int)
@Entity(tableName="units")
data class UnitRecord(@PrimaryKey(autoGenerate=true) val id:Long=0, val stairId:Long, val number:Int, val code:String, val owner:String="", val resident:String="", val phone:String="")
@Entity(tableName="charges")
data class Charge(@PrimaryKey(autoGenerate=true) val id:Long=0, val unitId:Long, val month:String, val amountRial:Long, val paidRial:Long=0, val createdAt:Long)
@Entity(tableName="payments")
data class Payment(@PrimaryKey(autoGenerate=true) val id:Long=0, val unitId:Long, val amountRial:Long, val paidAt:Long, val method:String, val note:String, val enteredBy:String, val voidedAt:Long?=null, val voidReason:String?=null, val voidedBy:String?=null)
@Entity(tableName="extra_assessments")
data class ExtraAssessment(@PrimaryKey(autoGenerate=true) val id:Long=0, val title:String, val method:String, val totalRial:Long, val createdAt:Long, val note:String, val enteredBy:String)
@Entity(tableName="extra_allocations")
data class ExtraAllocation(@PrimaryKey(autoGenerate=true) val id:Long=0, val assessmentId:Long, val unitId:Long, val amountRial:Long)
@Entity(tableName="payment_allocations")
data class PaymentAllocation(
 @PrimaryKey(autoGenerate=true) val id:Long=0,
 val paymentId:Long,
 val debtType:String,
 val debtId:Long,
 val amountRial:Long
)
@Entity(tableName="expenses")
data class Expense(@PrimaryKey(autoGenerate=true) val id:Long=0, val amountRial:Long, val paidAt:Long, val category:String, val note:String, val enteredBy:String, val cashTransactionId:Long?=null, val voidedAt:Long?=null, val voidReason:String?=null, val voidedBy:String?=null)

@Entity(tableName="cash_accounts")
data class CashAccount(@PrimaryKey val id:Long, val name:String, val type:String, val openingBalanceRial:Long=0, val active:Boolean=true)
@Entity(tableName="cash_transactions", indices=[Index("accountId"), Index("transferGroupId")])
data class CashTransaction(@PrimaryKey(autoGenerate=true) val id:Long=0, val accountId:Long, val type:String, val amountRial:Long, val occurredAt:Long, val category:String, val note:String, val enteredBy:String, val transferGroupId:String?=null, val linkedPaymentId:Long?=null, val linkedExpenseId:Long?=null, val voidedAt:Long?=null, val voidReason:String?=null, val voidedBy:String?=null)
@Entity(tableName="audit_logs", indices=[Index("entityType","entityId"), Index("occurredAt")])
data class AuditLog(@PrimaryKey(autoGenerate=true) val id:Long=0, val entityType:String, val entityId:Long, val action:String, val reason:String, val actor:String, val occurredAt:Long, val details:String="")

data class UnitListRow(val id:Long, val code:String, val owner:String, val resident:String, val phone:String)

@Dao interface BlockDao { @Insert suspend fun add(x:Block):Long; @Query("SELECT COUNT(*) FROM blocks") suspend fun count():Int }
@Dao interface StairDao { @Insert suspend fun add(x:Stair):Long; @Query("SELECT COUNT(*) FROM stairs") suspend fun count():Int }
@Dao interface UnitDao {
 @Insert suspend fun add(x:UnitRecord):Long
 @Update suspend fun update(x:UnitRecord)
 @Query("SELECT COUNT(*) FROM units") suspend fun count():Int
 @Query("SELECT units.id AS id, units.code AS code, units.owner AS owner, units.resident AS resident, units.phone AS phone FROM units ORDER BY units.code") fun rows():Flow<List<UnitListRow>>
 @Query("SELECT * FROM units WHERE id=:id") suspend fun get(id:Long):UnitRecord?
 @Query("SELECT * FROM units") suspend fun all():List<UnitRecord>
}
@Dao interface ChargeDao {
 @Insert suspend fun addAll(xs:List<Charge>)
 @Query("SELECT COUNT(*) FROM charges WHERE month=:m") suspend fun countMonth(m:String):Int
 @Query("SELECT * FROM charges WHERE unitId=:unitId ORDER BY createdAt,id") suspend fun forUnit(unitId:Long):List<Charge>
 @Query("SELECT * FROM charges ORDER BY createdAt,id") suspend fun all():List<Charge>
}
@Dao interface ExtraAssessmentDao {
 @Insert suspend fun add(x:ExtraAssessment):Long
 @Query("SELECT * FROM extra_assessments ORDER BY createdAt DESC") suspend fun all():List<ExtraAssessment>
 @Query("SELECT extra_allocations.*, extra_assessments.title AS assessmentTitle, extra_assessments.createdAt AS assessmentDate FROM extra_allocations INNER JOIN extra_assessments ON extra_assessments.id=extra_allocations.assessmentId WHERE extra_allocations.unitId=:unitId ORDER BY extra_assessments.createdAt, extra_allocations.id") suspend fun allocationsForUnit(unitId:Long):List<ExtraAllocationRow>
}
data class ExtraAllocationRow(val id:Long,val assessmentId:Long,val unitId:Long,val amountRial:Long,val assessmentTitle:String,val assessmentDate:Long)
@Dao interface ExtraAllocationDao { @Insert suspend fun addAll(xs:List<ExtraAllocation>) }
@Dao interface PaymentDao {
 @Insert suspend fun add(x:Payment):Long
 @Query("SELECT * FROM payments WHERE id=:id") suspend fun get(id:Long):Payment?
 @Update suspend fun update(x:Payment)
 @Query("SELECT * FROM payments WHERE unitId=:unitId ORDER BY paidAt,id") suspend fun forUnit(unitId:Long):List<Payment>
 @Query("SELECT * FROM payments ORDER BY paidAt,id") suspend fun all():List<Payment>
}
@Dao interface ExpenseDao {
 @Insert suspend fun add(x:Expense):Long
 @Query("SELECT * FROM expenses WHERE id=:id") suspend fun get(id:Long):Expense?
 @Update suspend fun update(x:Expense)
 @Query("SELECT * FROM expenses ORDER BY paidAt DESC") suspend fun all():List<Expense>
}
@Dao interface CashAccountDao {
 @Insert(onConflict=OnConflictStrategy.IGNORE) suspend fun addAll(xs:List<CashAccount>)
 @Query("SELECT * FROM cash_accounts WHERE active=1 ORDER BY id") suspend fun all():List<CashAccount>
 @Query("SELECT * FROM cash_accounts WHERE id=:id") suspend fun get(id:Long):CashAccount?
 @Update suspend fun update(x:CashAccount)
}
@Dao interface CashTransactionDao {
 @Insert suspend fun add(x:CashTransaction):Long
 @Query("SELECT * FROM cash_transactions WHERE id=:id") suspend fun get(id:Long):CashTransaction?
 @Query("SELECT * FROM cash_transactions WHERE linkedPaymentId=:paymentId AND voidedAt IS NULL") suspend fun activeForPayment(paymentId:Long):List<CashTransaction>
 @Query("SELECT * FROM cash_transactions WHERE transferGroupId=:group AND voidedAt IS NULL") suspend fun activeTransferGroup(group:String):List<CashTransaction>
 @Update suspend fun update(x:CashTransaction)
 @Query("SELECT * FROM cash_transactions WHERE accountId=:accountId ORDER BY occurredAt DESC,id DESC") suspend fun forAccount(accountId:Long):List<CashTransaction>
 @Query("SELECT * FROM cash_transactions ORDER BY occurredAt DESC,id DESC") suspend fun all():List<CashTransaction>
 @Query("SELECT COUNT(*) FROM cash_transactions WHERE accountId=:accountId") suspend fun countForAccount(accountId:Long):Int
 @Query("SELECT COALESCE(SUM(CASE WHEN type IN ('INCOME','TRANSFER_IN') THEN amountRial ELSE -amountRial END),0) FROM cash_transactions WHERE accountId=:accountId AND voidedAt IS NULL") suspend fun movementBalance(accountId:Long):Long
}

@Dao interface PaymentAllocationDao {
 @Insert suspend fun addAll(xs:List<PaymentAllocation>)
 @Query("SELECT COALESCE(SUM(payment_allocations.amountRial),0) FROM payment_allocations INNER JOIN payments ON payments.id=payment_allocations.paymentId WHERE payment_allocations.debtType=:type AND payment_allocations.debtId=:id AND payments.voidedAt IS NULL") suspend fun allocated(type:String,id:Long):Long
 @Query("SELECT * FROM payment_allocations WHERE paymentId=:paymentId ORDER BY id") suspend fun allocatedForPayment(paymentId:Long):List<PaymentAllocation>
 @Query("SELECT * FROM payment_allocations ORDER BY id") suspend fun all():List<PaymentAllocation>
}
@Dao interface AuditLogDao {
 @Insert suspend fun add(x:AuditLog):Long
 @Query("SELECT * FROM audit_logs ORDER BY occurredAt DESC,id DESC") suspend fun all():List<AuditLog>
 @Query("SELECT * FROM audit_logs WHERE entityType=:type AND entityId=:id ORDER BY occurredAt DESC,id DESC") suspend fun forEntity(type:String,id:Long):List<AuditLog>
}

@Database(entities=[Block::class,Stair::class,UnitRecord::class,Charge::class,Payment::class,Expense::class,ExtraAssessment::class,ExtraAllocation::class,PaymentAllocation::class,CashAccount::class,CashTransaction::class,AuditLog::class],version=5,exportSchema=false)
abstract class AppDb:RoomDatabase() {
 abstract fun blocks():BlockDao
 abstract fun stairs():StairDao
 abstract fun units():UnitDao
 abstract fun charges():ChargeDao
 abstract fun payments():PaymentDao
 abstract fun paymentAllocations():PaymentAllocationDao
 abstract fun expenses():ExpenseDao
 abstract fun extraAssessments():ExtraAssessmentDao
 abstract fun extraAllocations():ExtraAllocationDao
 abstract fun cashAccounts():CashAccountDao
 abstract fun cashTransactions():CashTransactionDao
 abstract fun auditLogs():AuditLogDao
}
object DbProvider {
 @Volatile private var instance:AppDb?=null
 fun get(c:Context):AppDb=instance?: synchronized(this) {
  instance?:run {
   val dbPassphrase = ir.setarkhan.accounting.DbEncryption.prepareRoomPassphrase(c.applicationContext)
   val factory = SupportOpenHelperFactory(dbPassphrase)
   val opened = Room.databaseBuilder(c.applicationContext,AppDb::class.java,"setarkhan.db")
   .openHelperFactory(factory)
   .addMigrations(object:Migration(1,2){ override fun migrate(db:SupportSQLiteDatabase){
    db.execSQL("CREATE TABLE IF NOT EXISTS extra_assessments (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, title TEXT NOT NULL, method TEXT NOT NULL, totalRial INTEGER NOT NULL, createdAt INTEGER NOT NULL, note TEXT NOT NULL, enteredBy TEXT NOT NULL)")
    db.execSQL("CREATE TABLE IF NOT EXISTS extra_allocations (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, assessmentId INTEGER NOT NULL, unitId INTEGER NOT NULL, amountRial INTEGER NOT NULL)")
   } })
   .addMigrations(object:Migration(2,3){ override fun migrate(db:SupportSQLiteDatabase){
    db.execSQL("CREATE TABLE IF NOT EXISTS payment_allocations (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, paymentId INTEGER NOT NULL, debtType TEXT NOT NULL, debtId INTEGER NOT NULL, amountRial INTEGER NOT NULL)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_payment_allocations_paymentId ON payment_allocations(paymentId)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_payment_allocations_debtType_debtId ON payment_allocations(debtType,debtId)")
   } })
   .addMigrations(object:Migration(3,4){ override fun migrate(db:SupportSQLiteDatabase){
    db.execSQL("CREATE TABLE IF NOT EXISTS cash_accounts (id INTEGER NOT NULL PRIMARY KEY, name TEXT NOT NULL, type TEXT NOT NULL, openingBalanceRial INTEGER NOT NULL, active INTEGER NOT NULL)")
    db.execSQL("CREATE TABLE IF NOT EXISTS cash_transactions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, accountId INTEGER NOT NULL, type TEXT NOT NULL, amountRial INTEGER NOT NULL, occurredAt INTEGER NOT NULL, category TEXT NOT NULL, note TEXT NOT NULL, enteredBy TEXT NOT NULL, transferGroupId TEXT, linkedPaymentId INTEGER)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_cash_transactions_accountId ON cash_transactions(accountId)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_cash_transactions_transferGroupId ON cash_transactions(transferGroupId)")
    db.execSQL("INSERT OR IGNORE INTO cash_accounts(id,name,type,openingBalanceRial,active) VALUES(1,'صندوق نقدی مجتمع ستارخان','CASH',0,1)")
    db.execSQL("INSERT OR IGNORE INTO cash_accounts(id,name,type,openingBalanceRial,active) VALUES(2,'حساب بانکی اصلی مجتمع ستارخان','BANK',0,1)")
   } })
   .addMigrations(object:Migration(4,5){ override fun migrate(db:SupportSQLiteDatabase){
    db.execSQL("ALTER TABLE payments ADD COLUMN voidedAt INTEGER")
    db.execSQL("ALTER TABLE payments ADD COLUMN voidReason TEXT")
    db.execSQL("ALTER TABLE payments ADD COLUMN voidedBy TEXT")
    db.execSQL("ALTER TABLE expenses ADD COLUMN cashTransactionId INTEGER")
    db.execSQL("ALTER TABLE expenses ADD COLUMN voidedAt INTEGER")
    db.execSQL("ALTER TABLE expenses ADD COLUMN voidReason TEXT")
    db.execSQL("ALTER TABLE expenses ADD COLUMN voidedBy TEXT")
    db.execSQL("ALTER TABLE cash_transactions ADD COLUMN linkedExpenseId INTEGER")
    db.execSQL("ALTER TABLE cash_transactions ADD COLUMN voidedAt INTEGER")
    db.execSQL("ALTER TABLE cash_transactions ADD COLUMN voidReason TEXT")
    db.execSQL("ALTER TABLE cash_transactions ADD COLUMN voidedBy TEXT")
    db.execSQL("CREATE TABLE IF NOT EXISTS audit_logs (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, entityType TEXT NOT NULL, entityId INTEGER NOT NULL, action TEXT NOT NULL, reason TEXT NOT NULL, actor TEXT NOT NULL, occurredAt INTEGER NOT NULL, details TEXT NOT NULL)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_audit_logs_entityType_entityId ON audit_logs(entityType,entityId)")
    db.execSQL("CREATE INDEX IF NOT EXISTS index_audit_logs_occurredAt ON audit_logs(occurredAt)")
   } }).build()
   try {
    // Force the encrypted connection and Room migrations to complete before deleting
    // the temporary plaintext rollback copy created during first-run conversion.
    opened.openHelper.writableDatabase
    ir.setarkhan.accounting.DbEncryption.commitPlaintextMigration(c.applicationContext)
    instance = opened
    opened
   } catch (failure: Throwable) {
    runCatching { opened.close() }
    ir.setarkhan.accounting.DbEncryption.rollbackPlaintextMigration(c.applicationContext)
    throw failure
   }
  }
 }
 fun close() { synchronized(this) { instance?.close(); instance=null } }
}
internal object SeedData {
 suspend fun create(db:AppDb, role:ir.setarkhan.accounting.AppRole):Int {
  ir.setarkhan.accounting.AuthorizationService.requireAllowed(
   role, ir.setarkhan.accounting.ProtectedOperation.INITIALIZE_COMPLEX
  )
  return db.withTransaction {
  db.cashAccounts().addAll(listOf(CashAccount(1,"صندوق نقدی مجتمع ستارخان","CASH"),CashAccount(2,"حساب بانکی اصلی مجتمع ستارخان","BANK")))
  if(db.units().count()>0) return@withTransaction db.units().count()
  ComplexStructure.validate()
  var total=0
  for(block in ComplexStructure.blocks) {
   val bid=db.blocks().add(Block(number=block.number))
   block.stairUnitCounts.forEachIndexed { stairIndex, n ->
    val stairNumber=stairIndex+1
    val sid=db.stairs().add(Stair(blockId=bid,number=stairNumber,unitsCount=n))
    for(u in 1..n) {
     db.units().add(UnitRecord(stairId=sid,number=u,code="B%02d-S%02d-U%02d".format(block.number,stairNumber,u)))
     total++
    }
   }
  }
  check(total == ComplexStructure.unitCount) { "تعداد واحدهای ایجادشده با ساختار مصوب مطابقت ندارد." }
  total
  }
 }
}
