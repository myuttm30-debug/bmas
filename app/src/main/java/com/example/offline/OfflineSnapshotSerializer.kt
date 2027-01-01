package com.example.offline

import com.example.data.*
import com.google.firebase.Timestamp
import org.json.JSONArray
import org.json.JSONObject
import java.util.Date

object OfflineSnapshotSerializer {

    const val KEY_MEMBERS = "members"
    const val KEY_SAVINGS = "savings"
    const val KEY_LOANS = "loans"
    const val KEY_REPAYMENTS = "repayments"
    const val KEY_EXPENSES = "expenses"
    const val KEY_FDR = "fdr"
    const val KEY_AREAS = "areas"
    const val KEY_COMMITTEE = "committee"
    const val KEY_PRODUCTS = "products"
    const val KEY_WELFARE = "welfare"
    const val KEY_BANK_ACCOUNTS = "bank_accounts"
    const val KEY_BANK_TX = "bank_tx"
    const val KEY_SALARIES = "salaries"
    const val KEY_ADJUSTMENTS = "adjustments"
    const val KEY_SETTINGS = "settings"
    const val KEY_UPDATES = "updates"
    const val KEY_NOTIFICATIONS = "notifications"
    const val KEY_ACTIVITY_LOGS = "activity_logs"
    const val KEY_PAYMENTS = "payments"
    const val KEY_E_RECEIPTS = "e_receipts"
    const val KEY_NOMINEES = "nominees"
    const val KEY_ADMIN_NOTIFICATIONS = "admin_notifications"

    private fun tsToMs(ts: Timestamp?): Long = ts?.toDate()?.time ?: 0L
    private fun msToTs(ms: Long): Timestamp? = if (ms > 0L) Timestamp(Date(ms)) else null

    private fun JSONObject.str(key: String, def: String = ""): String =
        if (has(key) && !isNull(key)) optString(key, def) else def

    private fun JSONObject.dbl(key: String, def: Double = 0.0): Double =
        if (has(key) && !isNull(key)) optDouble(key, def).let { if (it.isNaN()) def else it } else def

    private fun JSONObject.lng(key: String, def: Long = 0L): Long =
        if (has(key) && !isNull(key)) optLong(key, def) else def

    private fun JSONObject.bln(key: String, def: Boolean = false): Boolean =
        if (has(key) && !isNull(key)) optBoolean(key, def) else def

    private fun stringListToJson(list: List<String>): JSONArray = JSONArray().apply { list.forEach { put(it) } }
    private fun jsonToStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it)?.takeIf { s -> s.isNotEmpty() } }
    }

    private fun boolMapToJson(map: Map<String, Boolean>): JSONObject = JSONObject().apply {
        map.forEach { (k, v) -> put(k, v) }
    }

    private fun jsonToBoolMap(obj: JSONObject?): Map<String, Boolean> {
        if (obj == null) return emptyMap()
        val out = linkedMapOf<String, Boolean>()
        obj.keys().forEach { k -> out[k] = obj.optBoolean(k, false) }
        return out
    }

    fun memberToJson(m: Member): JSONObject = JSONObject().apply {
        put("id", m.id)
        put("userId", m.userId)
        put("memberCode", m.memberCode)
        put("name", m.name)
        put("username", m.username)
        put("email", m.email)
        put("phone", m.phone)
        put("address", m.address)
        put("role", m.role)
        put("status", m.status)
        put("mustChangePassword", m.mustChangePassword)
        put("loginEnabled", m.loginEnabled)
        put("joiningDate", m.joiningDate)
        put("totalSavings", m.totalSavings)
        put("totalLoanTaken", m.totalLoanTaken)
        put("totalLoanRepaid", m.totalLoanRepaid)
        put("photoUrl", m.photoUrl ?: "")
        put("normalizedPhone", m.normalizedPhone)
        put("normalizedEmail", m.normalizedEmail)
        put("preCreated", m.preCreated)
        put("accountLinked", m.accountLinked)
        put("commentsDisabled", m.commentsDisabled)
        put("nameEn", m.nameEn)
        put("fatherName", m.fatherName)
        put("motherName", m.motherName)
        put("dateOfBirth", m.dateOfBirth)
        put("gender", m.gender)
        put("bloodGroup", m.bloodGroup)
        put("occupation", m.occupation)
        put("nidNumber", m.nidNumber)
        put("presentAddress", m.presentAddress)
        put("permanentAddress", m.permanentAddress)
        put("areaId", m.areaId)
        put("areaName", m.areaName)
        put("accountNumber", m.accountNumber)
        put("admissionFee", m.admissionFee)
        put("initialDeposit", m.initialDeposit)
        put("notes", m.notes)
        put("permissions", boolMapToJson(m.permissions))
        put("updatedBy", m.updatedBy)
        put("clientMutationId", m.clientMutationId)
        put("policyNumber", m.policyNumber)
        put("policyStartDate", m.policyStartDate)
        put("policyEndDate", m.policyEndDate)
        put("policyStatus", m.policyStatus)
        put("nomineesCount", m.nomineesCount)
        put("scheduledSavingsDue", m.scheduledSavingsDue)
        put("pendingFineAmount", m.pendingFineAmount)
        put("fineReason", m.fineReason)
        put("specialPayableEnabled", m.specialPayableEnabled)
        put("specialPayableAmount", m.specialPayableAmount)
        put("membershipValidityType", m.membershipValidityType)
        put("membershipDurationValue", m.membershipDurationValue)
        put("membershipStartDate", m.membershipStartDate)
        put("membershipExpiryDate", m.membershipExpiryDate)
        put("membershipRenewedCount", m.membershipRenewedCount)
        put("membershipLastRenewedAt", m.membershipLastRenewedAt)
        put("membershipHistory", JSONArray().apply {
            m.membershipHistory.forEach { h ->
                put(JSONObject().apply {
                    put("actionType", h.actionType)
                    put("validityType", h.validityType)
                    put("durationValue", h.durationValue)
                    put("startDate", h.startDate)
                    put("previousExpiryDate", h.previousExpiryDate)
                    put("newExpiryDate", h.newExpiryDate)
                    put("changedBy", h.changedBy)
                    put("changedByName", h.changedByName)
                    put("changedAt", h.changedAt)
                    put("notes", h.notes)
                })
            }
        })
        put("createdAtMs", tsToMs(m.createdAt))
        put("updatedAtMs", tsToMs(m.updatedAt))
    }

    fun memberFromJson(o: JSONObject): Member = Member(
        id = o.str("id"),
        userId = o.str("userId"),
        memberCode = o.str("memberCode"),
        name = o.str("name"),
        username = o.str("username"),
        email = o.str("email"),
        phone = o.str("phone"),
        address = o.str("address"),
        role = o.str("role", "MEMBER"),
        status = o.str("status", "ACTIVE"),
        mustChangePassword = o.bln("mustChangePassword"),
        loginEnabled = o.bln("loginEnabled", true),
        joiningDate = o.str("joiningDate"),
        totalSavings = o.dbl("totalSavings"),
        totalLoanTaken = o.dbl("totalLoanTaken"),
        totalLoanRepaid = o.dbl("totalLoanRepaid"),
        photoUrl = o.str("photoUrl").takeIf { it.isNotBlank() },
        normalizedPhone = o.str("normalizedPhone"),
        normalizedEmail = o.str("normalizedEmail"),
        preCreated = o.bln("preCreated"),
        accountLinked = o.bln("accountLinked", true),
        commentsDisabled = o.bln("commentsDisabled"),
        nameEn = o.str("nameEn"),
        fatherName = o.str("fatherName"),
        motherName = o.str("motherName"),
        dateOfBirth = o.str("dateOfBirth"),
        gender = o.str("gender"),
        bloodGroup = o.str("bloodGroup"),
        occupation = o.str("occupation"),
        nidNumber = o.str("nidNumber"),
        presentAddress = o.str("presentAddress"),
        permanentAddress = o.str("permanentAddress"),
        areaId = o.str("areaId"),
        areaName = o.str("areaName"),
        accountNumber = o.str("accountNumber"),
        admissionFee = o.dbl("admissionFee"),
        initialDeposit = o.dbl("initialDeposit"),
        notes = o.str("notes"),
        permissions = jsonToBoolMap(o.optJSONObject("permissions")),
        updatedBy = o.str("updatedBy"),
        clientMutationId = o.str("clientMutationId"),
        policyNumber = o.str("policyNumber"),
        policyStartDate = o.str("policyStartDate"),
        policyEndDate = o.str("policyEndDate"),
        policyStatus = o.str("policyStatus", "ACTIVE"),
        nomineesCount = o.lng("nomineesCount"),
        scheduledSavingsDue = o.dbl("scheduledSavingsDue"),
        pendingFineAmount = o.dbl("pendingFineAmount"),
        fineReason = o.str("fineReason"),
        specialPayableEnabled = o.bln("specialPayableEnabled"),
        specialPayableAmount = o.dbl("specialPayableAmount"),
        membershipValidityType = o.str("membershipValidityType"),
        membershipDurationValue = o.optInt("membershipDurationValue", 0),
        membershipStartDate = o.str("membershipStartDate"),
        membershipExpiryDate = o.str("membershipExpiryDate"),
        membershipRenewedCount = o.optInt("membershipRenewedCount", 0),
        membershipLastRenewedAt = o.str("membershipLastRenewedAt"),
        membershipHistory = o.optJSONArray("membershipHistory")?.let { arr ->
            (0 until arr.length()).mapNotNull { idx ->
                val ho = arr.optJSONObject(idx) ?: return@mapNotNull null
                MembershipValidityHistoryEntry(
                    actionType = ho.str("actionType", "INITIAL"),
                    validityType = ho.str("validityType", "NONE"),
                    durationValue = ho.optInt("durationValue", 0),
                    startDate = ho.str("startDate"),
                    previousExpiryDate = ho.str("previousExpiryDate"),
                    newExpiryDate = ho.str("newExpiryDate"),
                    changedBy = ho.str("changedBy"),
                    changedByName = ho.str("changedByName"),
                    changedAt = ho.str("changedAt"),
                    notes = ho.str("notes")
                )
            }
        } ?: emptyList(),
        createdAt = msToTs(o.lng("createdAtMs")),
        updatedAt = msToTs(o.lng("updatedAtMs"))
    )

    fun serializeMembers(list: List<Member>): String =
        JSONArray().apply { list.forEach { put(memberToJson(it)) } }.toString()

    fun deserializeMembers(raw: String): List<Member> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map { memberFromJson(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun serializeSavings(list: List<SavingsTransaction>): String = JSONArray().apply {
        list.forEach { s ->
            put(JSONObject().apply {
                put("id", s.id)
                put("transactionCode", s.transactionCode)
                put("memberId", s.memberId)
                put("memberUserId", s.memberUserId)
                put("memberName", s.memberName)
                put("memberCode", s.memberCode)
                put("type", s.type)
                put("amount", s.amount)
                put("paymentMethod", s.paymentMethod)
                put("depositDate", s.depositDate)
                put("description", s.description)
                put("recordedBy", s.recordedBy)
                put("recordedByName", s.recordedByName)
                put("receiptNumber", s.receiptNumber)
                put("paymentRecordId", s.paymentRecordId)
                put("clientMutationId", s.clientMutationId)
                put("savingsType", s.savingsType)
                put("durationCount", s.durationCount)
                put("durationUnit", s.durationUnit)
                put("startDate", s.startDate)
                put("endDate", s.endDate)
                put("createdAtMs", tsToMs(s.createdAt))
                put("updatedAtMs", tsToMs(s.updatedAt))
            })
        }
    }.toString()

    fun deserializeSavings(raw: String): List<SavingsTransaction> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            SavingsTransaction(
                id = o.str("id"),
                transactionCode = o.str("transactionCode"),
                memberId = o.str("memberId"),
                memberUserId = o.str("memberUserId"),
                memberName = o.str("memberName"),
                memberCode = o.str("memberCode"),
                type = o.str("type", "DEPOSIT"),
                amount = o.dbl("amount"),
                paymentMethod = o.str("paymentMethod", "CASH"),
                depositDate = o.str("depositDate"),
                description = o.str("description"),
                recordedBy = o.str("recordedBy"),
                recordedByName = o.str("recordedByName"),
                receiptNumber = o.str("receiptNumber"),
                paymentRecordId = o.str("paymentRecordId"),
                clientMutationId = o.str("clientMutationId"),
                savingsType = o.str("savingsType"),
                durationCount = o.lng("durationCount").toInt(),
                durationUnit = o.str("durationUnit"),
                startDate = o.str("startDate"),
                endDate = o.str("endDate"),
                createdAt = msToTs(o.lng("createdAtMs")),
                updatedAt = msToTs(o.lng("updatedAtMs"))
            )
        }
    }.getOrDefault(emptyList())

    fun serializeLoans(list: List<LoanRecord>): String = JSONArray().apply {
        list.forEach { l ->
            put(JSONObject().apply {
                put("id", l.id)
                put("loanCode", l.loanCode)
                put("memberId", l.memberId)
                put("memberUserId", l.memberUserId)
                put("memberName", l.memberName)
                put("memberCode", l.memberCode)
                put("principalAmount", l.principalAmount)
                put("interestRate", l.interestRate)
                put("durationMonths", l.durationMonths)
                put("monthlyInstallment", l.monthlyInstallment)
                put("totalPayable", l.totalPayable)
                put("paidAmount", l.paidAmount)
                put("remainingBalance", l.remainingBalance)
                put("purpose", l.purpose)
                put("remarks", l.remarks)
                put("status", l.status)
                put("applicationDate", l.applicationDate)
                put("approvedBy", l.approvedBy ?: "")
                put("policyNumber", l.policyNumber)
                put("disbursementMethod", l.disbursementMethod)
                put("disbursementReference", l.disbursementReference)
                put("disbursementDate", l.disbursementDate)
                put("endDate", l.endDate)
                put("disbursementRemarks", l.disbursementRemarks)
                put("memberReceiptConfirmed", l.memberReceiptConfirmed)
                put("memberReceiptConfirmedAt", l.memberReceiptConfirmedAt)
                put("clientMutationId", l.clientMutationId)
                put("createdAtMs", tsToMs(l.createdAt))
                put("updatedAtMs", tsToMs(l.updatedAt))
            })
        }
    }.toString()

    fun deserializeLoans(raw: String): List<LoanRecord> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            LoanRecord(
                id = o.str("id"),
                loanCode = o.str("loanCode"),
                memberId = o.str("memberId"),
                memberUserId = o.str("memberUserId"),
                memberName = o.str("memberName"),
                memberCode = o.str("memberCode"),
                principalAmount = o.dbl("principalAmount"),
                interestRate = o.dbl("interestRate", 5.0),
                durationMonths = o.lng("durationMonths", 12L),
                monthlyInstallment = o.dbl("monthlyInstallment"),
                totalPayable = o.dbl("totalPayable"),
                paidAmount = o.dbl("paidAmount"),
                remainingBalance = o.dbl("remainingBalance"),
                purpose = o.str("purpose"),
                remarks = o.str("remarks"),
                status = o.str("status", "PENDING"),
                applicationDate = o.str("applicationDate"),
                approvedBy = o.str("approvedBy").takeIf { s -> s.isNotBlank() },
                policyNumber = o.str("policyNumber"),
                disbursementMethod = o.str("disbursementMethod", "CASH"),
                disbursementReference = o.str("disbursementReference"),
                disbursementDate = o.str("disbursementDate"),
                endDate = o.str("endDate"),
                disbursementRemarks = o.str("disbursementRemarks"),
                memberReceiptConfirmed = o.bln("memberReceiptConfirmed"),
                memberReceiptConfirmedAt = o.str("memberReceiptConfirmedAt"),
                clientMutationId = o.str("clientMutationId"),
                createdAt = msToTs(o.lng("createdAtMs")),
                updatedAt = msToTs(o.lng("updatedAtMs"))
            )
        }
    }.getOrDefault(emptyList())

    fun serializeRepayments(list: List<LoanRepayment>): String = JSONArray().apply {
        list.forEach { r ->
            put(JSONObject().apply {
                put("id", r.id)
                put("repaymentCode", r.repaymentCode)
                put("loanId", r.loanId)
                put("memberId", r.memberId)
                put("memberUserId", r.memberUserId)
                put("memberName", r.memberName)
                put("amount", r.amount)
                put("paymentMethod", r.paymentMethod)
                put("paymentDate", r.paymentDate)
                put("remarks", r.remarks)
                put("recordedBy", r.recordedBy)
                put("receiptNumber", r.receiptNumber)
                put("policyNumber", r.policyNumber)
                put("clientMutationId", r.clientMutationId)
                put("createdAtMs", tsToMs(r.createdAt))
            })
        }
    }.toString()

    fun deserializeRepayments(raw: String): List<LoanRepayment> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            LoanRepayment(
                id = o.str("id"),
                repaymentCode = o.str("repaymentCode"),
                loanId = o.str("loanId"),
                memberId = o.str("memberId"),
                memberUserId = o.str("memberUserId"),
                memberName = o.str("memberName"),
                amount = o.dbl("amount"),
                paymentMethod = o.str("paymentMethod", "CASH"),
                paymentDate = o.str("paymentDate"),
                remarks = o.str("remarks"),
                recordedBy = o.str("recordedBy"),
                receiptNumber = o.str("receiptNumber"),
                policyNumber = o.str("policyNumber"),
                clientMutationId = o.str("clientMutationId"),
                createdAt = msToTs(o.lng("createdAtMs"))
            )
        }
    }.getOrDefault(emptyList())

    fun serializeExpenses(list: List<Expense>): String = JSONArray().apply {
        list.forEach { e ->
            put(JSONObject().apply {
                put("id", e.id)
                put("expenseCode", e.expenseCode)
                put("category", e.category)
                put("amount", e.amount)
                put("expenseDate", e.expenseDate)
                put("description", e.description)
                put("recordedBy", e.recordedBy)
                put("recordedByName", e.recordedByName)
                put("entryType", e.entryType)
                put("source", e.source)
                put("clientMutationId", e.clientMutationId)
                put("createdAtMs", tsToMs(e.createdAt))
                put("updatedAtMs", tsToMs(e.updatedAt))
            })
        }
    }.toString()

    fun deserializeExpenses(raw: String): List<Expense> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Expense(
                id = o.str("id"),
                expenseCode = o.str("expenseCode"),
                category = o.str("category", "OTHER"),
                amount = o.dbl("amount"),
                expenseDate = o.str("expenseDate"),
                description = o.str("description"),
                recordedBy = o.str("recordedBy"),
                recordedByName = o.str("recordedByName"),
                entryType = o.str("entryType", "EXPENSE"),
                source = o.str("source"),
                clientMutationId = o.str("clientMutationId"),
                createdAt = msToTs(o.lng("createdAtMs")),
                updatedAt = msToTs(o.lng("updatedAtMs"))
            )
        }
    }.getOrDefault(emptyList())

    fun serializeFdr(list: List<FdrAccount>): String = JSONArray().apply {
        list.forEach { f ->
            put(JSONObject().apply {
                put("id", f.id)
                put("fdrAccountNumber", f.fdrAccountNumber)
                put("memberId", f.memberId)
                put("memberUserId", f.memberUserId)
                put("memberCode", f.memberCode)
                put("memberName", f.memberName)
                put("depositAmount", f.depositAmount)
                put("openingDate", f.openingDate)
                put("maturityDate", f.maturityDate)
                put("durationMonths", f.durationMonths)
                put("annualInterestRate", f.annualInterestRate)
                put("profitCalculationMethod", f.profitCalculationMethod)
                put("expectedProfit", f.expectedProfit)
                put("maturityAmount", f.maturityAmount)
                put("paymentMethod", f.paymentMethod)
                put("notes", f.notes)
                put("status", f.status)
                put("closedDate", f.closedDate ?: "")
                put("closureRemarks", f.closureRemarks)
                put("closedBy", f.closedBy ?: "")
                put("createdBy", f.createdBy)
                put("createdByName", f.createdByName)
                put("clientMutationId", f.clientMutationId)
                put("createdAtMs", tsToMs(f.createdAt))
                put("updatedAtMs", tsToMs(f.updatedAt))
            })
        }
    }.toString()

    fun deserializeFdr(raw: String): List<FdrAccount> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            FdrAccount(
                id = o.str("id"),
                fdrAccountNumber = o.str("fdrAccountNumber"),
                memberId = o.str("memberId"),
                memberUserId = o.str("memberUserId"),
                memberCode = o.str("memberCode"),
                memberName = o.str("memberName"),
                depositAmount = o.dbl("depositAmount"),
                openingDate = o.str("openingDate"),
                maturityDate = o.str("maturityDate"),
                durationMonths = o.lng("durationMonths", 12L),
                annualInterestRate = o.dbl("annualInterestRate", 10.0),
                profitCalculationMethod = o.str("profitCalculationMethod", "SIMPLE"),
                expectedProfit = o.dbl("expectedProfit"),
                maturityAmount = o.dbl("maturityAmount"),
                paymentMethod = o.str("paymentMethod", "CASH"),
                notes = o.str("notes"),
                status = o.str("status", "ACTIVE"),
                closedDate = o.str("closedDate").takeIf { s -> s.isNotBlank() },
                closureRemarks = o.str("closureRemarks"),
                closedBy = o.str("closedBy").takeIf { s -> s.isNotBlank() },
                createdBy = o.str("createdBy"),
                createdByName = o.str("createdByName"),
                clientMutationId = o.str("clientMutationId"),
                createdAt = msToTs(o.lng("createdAtMs")),
                updatedAt = msToTs(o.lng("updatedAtMs"))
            )
        }
    }.getOrDefault(emptyList())

    fun serializeAreas(list: List<AreaRecord>): String = JSONArray().apply {
        list.forEach { a ->
            put(JSONObject().apply {
                put("id", a.id)
                put("areaCode", a.areaCode)
                put("name", a.name)
                put("upazilaOrZone", a.upazilaOrZone)
                put("description", a.description)
                put("collectorName", a.collectorName)
                put("active", a.active)
                put("createdBy", a.createdBy)
                put("updatedBy", a.updatedBy)
                put("clientMutationId", a.clientMutationId)
                put("createdAtMs", tsToMs(a.createdAt))
                put("updatedAtMs", tsToMs(a.updatedAt))
            })
        }
    }.toString()

    fun deserializeAreas(raw: String): List<AreaRecord> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            AreaRecord(
                id = o.str("id"),
                areaCode = o.str("areaCode"),
                name = o.str("name"),
                upazilaOrZone = o.str("upazilaOrZone"),
                description = o.str("description"),
                collectorName = o.str("collectorName"),
                active = o.bln("active", true),
                createdBy = o.str("createdBy"),
                updatedBy = o.str("updatedBy"),
                clientMutationId = o.str("clientMutationId"),
                createdAt = msToTs(o.lng("createdAtMs")),
                updatedAt = msToTs(o.lng("updatedAtMs"))
            )
        }
    }.getOrDefault(emptyList())

    fun serializeCommittee(list: List<CommitteeMemberRecord>): String = JSONArray().apply {
        list.forEach { c ->
            put(JSONObject().apply {
                put("id", c.id)
                put("committeeCode", c.committeeCode)
                put("memberId", c.memberId)
                put("memberCode", c.memberCode)
                put("name", c.name)
                put("designation", c.designation)
                put("phone", c.phone)
                put("termStart", c.termStart)
                put("termEnd", c.termEnd)
                put("responsibilities", c.responsibilities)
                put("active", c.active)
                put("createdBy", c.createdBy)
                put("clientMutationId", c.clientMutationId)
                put("createdAtMs", tsToMs(c.createdAt))
                put("updatedAtMs", tsToMs(c.updatedAt))
            })
        }
    }.toString()

    fun deserializeCommittee(raw: String): List<CommitteeMemberRecord> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            CommitteeMemberRecord(
                id = o.str("id"),
                committeeCode = o.str("committeeCode"),
                memberId = o.str("memberId"),
                memberCode = o.str("memberCode"),
                name = o.str("name"),
                designation = o.str("designation"),
                phone = o.str("phone"),
                termStart = o.str("termStart"),
                termEnd = o.str("termEnd"),
                responsibilities = o.str("responsibilities"),
                active = o.bln("active", true),
                createdBy = o.str("createdBy"),
                clientMutationId = o.str("clientMutationId"),
                createdAt = msToTs(o.lng("createdAtMs")),
                updatedAt = msToTs(o.lng("updatedAtMs"))
            )
        }
    }.getOrDefault(emptyList())

    fun serializeProducts(list: List<SocietyProductRecord>): String = JSONArray().apply {
        list.forEach { p ->
            put(JSONObject().apply {
                put("id", p.id)
                put("productCode", p.productCode)
                put("productType", p.productType)
                put("name", p.name)
                put("interestOrProfitRate", p.interestOrProfitRate)
                put("minAmount", p.minAmount)
                put("maxAmount", p.maxAmount)
                put("durationMonths", p.durationMonths)
                put("active", p.active)
                put("description", p.description)
                put("createdBy", p.createdBy)
                put("clientMutationId", p.clientMutationId)
                put("createdAtMs", tsToMs(p.createdAt))
                put("updatedAtMs", tsToMs(p.updatedAt))
            })
        }
    }.toString()

    fun deserializeProducts(raw: String): List<SocietyProductRecord> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            SocietyProductRecord(
                id = o.str("id"),
                productCode = o.str("productCode"),
                productType = o.str("productType", "SAVINGS"),
                name = o.str("name"),
                interestOrProfitRate = o.dbl("interestOrProfitRate"),
                minAmount = o.dbl("minAmount"),
                maxAmount = o.dbl("maxAmount"),
                durationMonths = o.lng("durationMonths", 12L),
                active = o.bln("active", true),
                description = o.str("description"),
                createdBy = o.str("createdBy"),
                clientMutationId = o.str("clientMutationId"),
                createdAt = msToTs(o.lng("createdAtMs")),
                updatedAt = msToTs(o.lng("updatedAtMs"))
            )
        }
    }.getOrDefault(emptyList())

    fun serializeWelfare(list: List<WelfareTransaction>): String = JSONArray().apply {
        list.forEach { w ->
            put(JSONObject().apply {
                put("id", w.id)
                put("txCode", w.txCode)
                put("entryType", w.entryType)
                put("memberId", w.memberId)
                put("memberName", w.memberName)
                put("memberCode", w.memberCode)
                put("amount", w.amount)
                put("paymentMethod", w.paymentMethod)
                put("entryDate", w.entryDate)
                put("purpose", w.purpose)
                put("recordedBy", w.recordedBy)
                put("recordedByName", w.recordedByName)
                put("clientMutationId", w.clientMutationId)
                put("createdAtMs", tsToMs(w.createdAt))
                put("updatedAtMs", tsToMs(w.updatedAt))
            })
        }
    }.toString()

    fun deserializeWelfare(raw: String): List<WelfareTransaction> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            WelfareTransaction(
                id = o.str("id"),
                txCode = o.str("txCode"),
                entryType = o.str("entryType", "CONTRIBUTION"),
                memberId = o.str("memberId"),
                memberName = o.str("memberName"),
                memberCode = o.str("memberCode"),
                amount = o.dbl("amount"),
                paymentMethod = o.str("paymentMethod", "CASH"),
                entryDate = o.str("entryDate"),
                purpose = o.str("purpose"),
                recordedBy = o.str("recordedBy"),
                recordedByName = o.str("recordedByName"),
                clientMutationId = o.str("clientMutationId"),
                createdAt = msToTs(o.lng("createdAtMs")),
                updatedAt = msToTs(o.lng("updatedAtMs"))
            )
        }
    }.getOrDefault(emptyList())

    fun serializeBankAccounts(list: List<BankAccountRecord>): String = JSONArray().apply {
        list.forEach { b ->
            put(JSONObject().apply {
                put("id", b.id)
                put("accountCode", b.accountCode)
                put("bankName", b.bankName)
                put("branchName", b.branchName)
                put("accountNumber", b.accountNumber)
                put("accountHolderName", b.accountHolderName)
                put("accountType", b.accountType)
                put("currentBalance", b.currentBalance)
                put("active", b.active)
                put("notes", b.notes)
                put("updatedBy", b.updatedBy)
                put("clientMutationId", b.clientMutationId)
                put("createdAtMs", tsToMs(b.createdAt))
                put("updatedAtMs", tsToMs(b.updatedAt))
            })
        }
    }.toString()

    fun deserializeBankAccounts(raw: String): List<BankAccountRecord> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            BankAccountRecord(
                id = o.str("id"),
                accountCode = o.str("accountCode"),
                bankName = o.str("bankName"),
                branchName = o.str("branchName"),
                accountNumber = o.str("accountNumber"),
                accountHolderName = o.str("accountHolderName"),
                accountType = o.str("accountType", "CURRENT"),
                currentBalance = o.dbl("currentBalance"),
                active = o.bln("active", true),
                notes = o.str("notes"),
                updatedBy = o.str("updatedBy"),
                clientMutationId = o.str("clientMutationId"),
                createdAt = msToTs(o.lng("createdAtMs")),
                updatedAt = msToTs(o.lng("updatedAtMs"))
            )
        }
    }.getOrDefault(emptyList())

    fun serializeBankTx(list: List<BankTransactionRecord>): String = JSONArray().apply {
        list.forEach { t ->
            put(JSONObject().apply {
                put("id", t.id)
                put("txCode", t.txCode)
                put("bankAccountId", t.bankAccountId)
                put("bankName", t.bankName)
                put("accountNumber", t.accountNumber)
                put("entryType", t.entryType)
                put("amount", t.amount)
                put("entryDate", t.entryDate)
                put("referenceNumber", t.referenceNumber)
                put("description", t.description)
                put("recordedBy", t.recordedBy)
                put("clientMutationId", t.clientMutationId)
                put("createdAtMs", tsToMs(t.createdAt))
                put("updatedAtMs", tsToMs(t.updatedAt))
            })
        }
    }.toString()

    fun deserializeBankTx(raw: String): List<BankTransactionRecord> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            BankTransactionRecord(
                id = o.str("id"),
                txCode = o.str("txCode"),
                bankAccountId = o.str("bankAccountId"),
                bankName = o.str("bankName"),
                accountNumber = o.str("accountNumber"),
                entryType = o.str("entryType", "DEPOSIT"),
                amount = o.dbl("amount"),
                entryDate = o.str("entryDate"),
                referenceNumber = o.str("referenceNumber"),
                description = o.str("description"),
                recordedBy = o.str("recordedBy"),
                clientMutationId = o.str("clientMutationId"),
                createdAt = msToTs(o.lng("createdAtMs")),
                updatedAt = msToTs(o.lng("updatedAtMs"))
            )
        }
    }.getOrDefault(emptyList())

    fun serializeSalaries(list: List<StaffSalaryRecord>): String = JSONArray().apply {
        list.forEach { s ->
            put(JSONObject().apply {
                put("id", s.id)
                put("salaryCode", s.salaryCode)
                put("staffName", s.staffName)
                put("designation", s.designation)
                put("phone", s.phone)
                put("salaryMonth", s.salaryMonth)
                put("baseAmount", s.baseAmount)
                put("bonusAmount", s.bonusAmount)
                put("deductionAmount", s.deductionAmount)
                put("netAmount", s.netAmount)
                put("paymentMethod", s.paymentMethod)
                put("paymentDate", s.paymentDate)
                put("status", s.status)
                put("notes", s.notes)
                put("recordedBy", s.recordedBy)
                put("clientMutationId", s.clientMutationId)
                put("createdAtMs", tsToMs(s.createdAt))
                put("updatedAtMs", tsToMs(s.updatedAt))
            })
        }
    }.toString()

    fun deserializeSalaries(raw: String): List<StaffSalaryRecord> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            StaffSalaryRecord(
                id = o.str("id"),
                salaryCode = o.str("salaryCode"),
                staffName = o.str("staffName"),
                designation = o.str("designation"),
                phone = o.str("phone"),
                salaryMonth = o.str("salaryMonth"),
                baseAmount = o.dbl("baseAmount"),
                bonusAmount = o.dbl("bonusAmount"),
                deductionAmount = o.dbl("deductionAmount"),
                netAmount = o.dbl("netAmount"),
                paymentMethod = o.str("paymentMethod", "CASH"),
                paymentDate = o.str("paymentDate"),
                status = o.str("status", "PAID"),
                notes = o.str("notes"),
                recordedBy = o.str("recordedBy"),
                clientMutationId = o.str("clientMutationId"),
                createdAt = msToTs(o.lng("createdAtMs")),
                updatedAt = msToTs(o.lng("updatedAtMs"))
            )
        }
    }.getOrDefault(emptyList())

    fun serializeAdjustments(list: List<FinancialAdjustmentRecord>): String = JSONArray().apply {
        list.forEach { a ->
            put(JSONObject().apply {
                put("id", a.id)
                put("adjustmentCode", a.adjustmentCode)
                put("memberId", a.memberId)
                put("memberUserId", a.memberUserId)
                put("memberName", a.memberName)
                put("memberCode", a.memberCode)
                put("targetBucket", a.targetBucket)
                put("direction", a.direction)
                put("amount", a.amount)
                put("reason", a.reason)
                put("adjustedDate", a.adjustedDate)
                put("approvedBy", a.approvedBy)
                put("approvedByName", a.approvedByName)
                put("clientMutationId", a.clientMutationId)
                put("createdAtMs", tsToMs(a.createdAt))
            })
        }
    }.toString()

    fun deserializeAdjustments(raw: String): List<FinancialAdjustmentRecord> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            FinancialAdjustmentRecord(
                id = o.str("id"),
                adjustmentCode = o.str("adjustmentCode"),
                memberId = o.str("memberId"),
                memberUserId = o.str("memberUserId"),
                memberName = o.str("memberName"),
                memberCode = o.str("memberCode"),
                targetBucket = o.str("targetBucket", "SAVINGS"),
                direction = o.str("direction", "INCREASE"),
                amount = o.dbl("amount"),
                reason = o.str("reason"),
                adjustedDate = o.str("adjustedDate"),
                approvedBy = o.str("approvedBy"),
                approvedByName = o.str("approvedByName"),
                clientMutationId = o.str("clientMutationId"),
                createdAt = msToTs(o.lng("createdAtMs"))
            )
        }
    }.getOrDefault(emptyList())

    fun settingsToJson(s: SocietySettings): JSONObject = JSONObject().apply {
        put("id", s.id)
        put("societyNameBn", s.societyNameBn)
        put("societyNameEn", s.societyNameEn)
        put("logoUri", s.logoUri)
        put("contactPhone", s.contactPhone)
        put("contactEmail", s.contactEmail)
        put("address", s.address)
        put("currencyCode", s.currencyCode)
        put("currencySymbol", s.currencySymbol)
        put("defaultInterestRate", s.defaultInterestRate)
        put("monthlySavingsTarget", s.monthlySavingsTarget)
        put("allowMemberLoanRequests", s.allowMemberLoanRequests)
        put("allowMemberWithdrawals", s.allowMemberWithdrawals)
        put("memberHomepageEnabled", s.memberHomepageEnabled)
        put("mediaCommentsEnabled", s.mediaCommentsEnabled)
        put("logoHistory", stringListToJson(s.logoHistory))
        put("iconPreset", s.iconPreset)
        put("appTaglineBn", s.appTaglineBn)
        put("adminMobileBankingNumber", s.adminMobileBankingNumber)
        put("bkashEnabled", s.bkashEnabled)
        put("nagadEnabled", s.nagadEnabled)
        put("rocketEnabled", s.rocketEnabled)
        put("bankDepositEnabled", s.bankDepositEnabled)
        put("bankDepositAccounts", JSONArray().apply {
            s.bankDepositAccounts.forEach { acc ->
                put(JSONObject().apply {
                    put("bankName", acc.bankName)
                    put("accountHolderName", acc.accountHolderName)
                    put("accountNumber", acc.accountNumber)
                    put("branchName", acc.branchName)
                    put("routingNumber", acc.routingNumber)
                    put("accountType", acc.accountType)
                    put("active", acc.active)
                })
            }
        })
        put("adminNotificationPrefs", boolMapToJson(s.adminNotificationPrefs))
        put("adminOnlineNotificationEnabled", s.adminOnlineNotificationEnabled)
        put("adminSmsNotificationEnabled", s.adminSmsNotificationEnabled)
        put("memberAutoSmsEnabled", s.memberAutoSmsEnabled)
        put("savingsProfitRatePrimary", s.savingsProfitRatePrimary)
        put("savingsProfitRateSecondary", s.savingsProfitRateSecondary)
        put("savingsCalculatorRuleNote", s.savingsCalculatorRuleNote)
        put("memberCallEnabled", s.memberCallEnabled)
        put("memberDirectChatEnabled", s.memberDirectChatEnabled)
        put("adminContactHoursNote", s.adminContactHoursNote)
        put("onlineCallEnabled", s.onlineCallEnabled)
        put("turnServerUrl", s.turnServerUrl)
        put("turnUsername", s.turnUsername)
        put("turnPassword", s.turnPassword)
        put("updatedBy", s.updatedBy)
        put("createdAtMs", tsToMs(s.createdAt))
        put("updatedAtMs", tsToMs(s.updatedAt))
    }

    fun settingsFromJson(o: JSONObject): SocietySettings {
        val bankArr = o.optJSONArray("bankDepositAccounts")
        val bankList = if (bankArr != null) {
            (0 until bankArr.length()).mapNotNull { idx ->
                bankArr.optJSONObject(idx)?.let { b ->
                    AdminBankDepositInfo(
                        bankName = b.str("bankName"),
                        accountHolderName = b.str("accountHolderName"),
                        accountNumber = b.str("accountNumber"),
                        branchName = b.str("branchName"),
                        routingNumber = b.str("routingNumber"),
                        accountType = b.str("accountType", "CURRENT"),
                        active = b.bln("active", true)
                    )
                }
            }
        } else emptyList()
        val notifPrefs = jsonToBoolMap(o.optJSONObject("adminNotificationPrefs"))
            .ifEmpty { SocietyConstants.DEFAULT_ADMIN_NOTIFICATION_PREFS }
        return SocietySettings(
            id = o.str("id", "general"),
            societyNameBn = o.str("societyNameBn", "বন্ধু মহল আস্থা সমিতি"),
            societyNameEn = o.str("societyNameEn", "Bondhu Mohol Astha Somiti"),
            logoUri = o.str("logoUri"),
            contactPhone = o.str("contactPhone", "+880 1700-000000"),
            contactEmail = o.str("contactEmail", "contact@asthasomiti.org"),
            address = o.str("address", "ঢাকা, বাংলাদেশ"),
            currencyCode = o.str("currencyCode", "BDT"),
            currencySymbol = o.str("currencySymbol", "৳"),
            defaultInterestRate = o.dbl("defaultInterestRate", 5.0),
            monthlySavingsTarget = o.dbl("monthlySavingsTarget", 1000.0),
            allowMemberLoanRequests = o.bln("allowMemberLoanRequests", true),
            allowMemberWithdrawals = o.bln("allowMemberWithdrawals", true),
            memberHomepageEnabled = o.bln("memberHomepageEnabled", false),
            mediaCommentsEnabled = o.bln("mediaCommentsEnabled", true),
            logoHistory = jsonToStringList(o.optJSONArray("logoHistory")),
            iconPreset = o.str("iconPreset", "DEFAULT"),
            appTaglineBn = o.str("appTaglineBn", "একতা, সঞ্চয় ও পারস্পরিক আস্থার নির্ভরযোগ্য প্রতীক"),
            adminMobileBankingNumber = o.str("adminMobileBankingNumber", "01791052364"),
            bkashEnabled = o.bln("bkashEnabled", true),
            nagadEnabled = o.bln("nagadEnabled", false),
            rocketEnabled = o.bln("rocketEnabled", false),
            bankDepositEnabled = o.bln("bankDepositEnabled", false),
            bankDepositAccounts = bankList,
            adminNotificationPrefs = notifPrefs,
            adminOnlineNotificationEnabled = o.bln("adminOnlineNotificationEnabled", true),
            adminSmsNotificationEnabled = o.bln("adminSmsNotificationEnabled", false),
            memberAutoSmsEnabled = o.bln("memberAutoSmsEnabled", false),
            savingsProfitRatePrimary = o.dbl("savingsProfitRatePrimary", 10.0),
            savingsProfitRateSecondary = o.dbl("savingsProfitRateSecondary", 20.0),
            savingsCalculatorRuleNote = o.str(
                "savingsCalculatorRuleNote",
                "বিশেষ নির্দেশনা: লাভের হিসাবটি এখানে মোট জমাকৃত আসলের ওপর সরল ১০% বা ২০% হিসেবে দেখানো হয়েছে। এটি প্রকৃত চুক্তিভিত্তিক মুনাফার নিশ্চয়তা নয়।"
            ),
            memberCallEnabled = o.bln("memberCallEnabled", true),
            memberDirectChatEnabled = o.bln("memberDirectChatEnabled", true),
            adminContactHoursNote = o.str(
                "adminContactHoursNote",
                "প্রতিদিন সকাল ৯:০০ – রাত ৯:০০ পর্যন্ত"
            ),
            onlineCallEnabled = o.bln("onlineCallEnabled", true),
            turnServerUrl = o.str("turnServerUrl"),
            turnUsername = o.str("turnUsername"),
            turnPassword = o.str("turnPassword"),
            updatedBy = o.str("updatedBy"),
            createdAt = msToTs(o.lng("createdAtMs")),
            updatedAt = msToTs(o.lng("updatedAtMs"))
        )
    }

    fun serializeSettings(s: SocietySettings): String = settingsToJson(s).toString()

    fun deserializeSettings(raw: String): SocietySettings? = runCatching {
        settingsFromJson(JSONObject(raw))
    }.getOrNull()

    fun serializeUpdates(list: List<SocietyUpdate>): String = JSONArray().apply {
        list.forEach { u ->
            put(JSONObject().apply {
                put("id", u.id)
                put("title", u.title)
                put("content", u.content)
                put("category", u.category)
                put("published", u.published)
                put("authorId", u.authorId)
                put("authorName", u.authorName)
                put("imageUrl", u.imageUrl ?: "")
                put("storagePath", u.storagePath ?: "")
                put("createdAtMs", tsToMs(u.createdAt))
                put("updatedAtMs", tsToMs(u.updatedAt))
            })
        }
    }.toString()

    fun deserializeUpdates(raw: String): List<SocietyUpdate> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            SocietyUpdate(
                id = o.str("id"),
                title = o.str("title"),
                content = o.str("content"),
                category = o.str("category", "NOTICE"),
                published = o.bln("published", true),
                authorId = o.str("authorId"),
                authorName = o.str("authorName"),
                imageUrl = o.str("imageUrl").takeIf { s -> s.isNotBlank() },
                storagePath = o.str("storagePath").takeIf { s -> s.isNotBlank() },
                createdAt = msToTs(o.lng("createdAtMs")),
                updatedAt = msToTs(o.lng("updatedAtMs"))
            )
        }
    }.getOrDefault(emptyList())

    fun serializeNotifications(list: List<NotificationItem>): String = JSONArray().apply {
        list.forEach { n ->
            put(JSONObject().apply {
                put("id", n.id)
                put("title", n.title)
                put("message", n.message)
                put("targetType", n.targetType)
                put("targetUserId", n.targetUserId)
                put("targetMemberName", n.targetMemberName)
                put("category", n.category)
                put("deepLinkType", n.deepLinkType)
                put("deepLinkId", n.deepLinkId)
                put("readByUids", stringListToJson(n.readByUids))
                put("createdBy", n.createdBy)
                put("createdByName", n.createdByName)
                put("createdAtMs", tsToMs(n.createdAt))
                put("updatedAtMs", tsToMs(n.updatedAt))
            })
        }
    }.toString()

    fun deserializeNotifications(raw: String): List<NotificationItem> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            NotificationItem(
                id = o.str("id"),
                title = o.str("title"),
                message = o.str("message"),
                targetType = o.str("targetType", "ALL"),
                targetUserId = o.str("targetUserId", "ALL"),
                targetMemberName = o.str("targetMemberName"),
                category = o.str("category", "ANNOUNCEMENT"),
                deepLinkType = o.str("deepLinkType"),
                deepLinkId = o.str("deepLinkId"),
                readByUids = jsonToStringList(o.optJSONArray("readByUids")),
                createdBy = o.str("createdBy"),
                createdByName = o.str("createdByName"),
                createdAt = msToTs(o.lng("createdAtMs")),
                updatedAt = msToTs(o.lng("updatedAtMs"))
            )
        }
    }.getOrDefault(emptyList())

    fun serializeActivityLogs(list: List<ActivityLog>): String = JSONArray().apply {
        list.take(300).forEach { a ->
            put(JSONObject().apply {
                put("id", a.id)
                put("action", a.action)
                put("entityType", a.entityType)
                put("entityId", a.entityId)
                put("details", a.details)
                put("actorId", a.actorId)
                put("actorName", a.actorName)
                put("actorRole", a.actorRole)
                put("createdAtMs", tsToMs(a.createdAt))
            })
        }
    }.toString()

    fun deserializeActivityLogs(raw: String): List<ActivityLog> = runCatching {
        val arr = JSONArray(raw)
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            ActivityLog(
                id = o.str("id"),
                action = o.str("action"),
                entityType = o.str("entityType"),
                entityId = o.str("entityId"),
                details = o.str("details"),
                actorId = o.str("actorId"),
                actorName = o.str("actorName"),
                actorRole = o.str("actorRole", "SUPER_ADMIN"),
                createdAt = msToTs(o.lng("createdAtMs"))
            )
        }
    }.getOrDefault(emptyList())
}
