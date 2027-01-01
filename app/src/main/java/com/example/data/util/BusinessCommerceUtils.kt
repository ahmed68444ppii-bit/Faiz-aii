package com.example.data.util

import com.example.data.model.Customer
import com.example.data.model.KnowledgeCategory
import com.example.data.model.KnowledgeItem
import com.example.data.model.OrderRecord
import com.example.data.model.OrderStatus
import com.example.data.model.PaymentMethodConfig
import com.example.data.model.ServiceItem
import com.example.data.model.SubscriptionPlan
import com.example.data.model.Supplier
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object BusinessCommerceUtils {

    fun calculateProfit(buyPrice: Double, sellPrice: Double): Double =
        (sellPrice - buyPrice).let { kotlin.math.round(it * 100.0) / 100.0 }

    fun clampNegotiatedPrice(
        proposedPrice: Double,
        sellPrice: Double,
        minAllowedPrice: Double,
        maxDiscountPercent: Int = 100
    ): Double {
        val discountFloor = sellPrice * (1.0 - maxDiscountPercent.coerceIn(0, 100) / 100.0)
        val effectiveMin = maxOf(minAllowedPrice, discountFloor).coerceAtMost(sellPrice)
        return proposedPrice.coerceIn(effectiveMin, sellPrice)
    }

    fun buildDynamicWelcomeMessage(template: String, businessName: String): String {
        val safeName = businessName.trim().ifBlank { "متجرنا" }
        val base = template.trim().ifBlank {
            "👋 أهلاً وسهلاً بك في [اسم النشاط]\n✨ يسعدنا خدمتك.\nكيف نقدر نساعدك اليوم؟"
        }
        return base
            .replace("[اسم النشاط]", safeName)
            .replace("{businessName}", safeName)
    }

    fun generateOrderNumber(sequenceHint: Int = 0): String {
        val day = SimpleDateFormat("yyMMdd", Locale.US).format(Date())
        val suffix = ((System.currentTimeMillis() % 9000) + 1000 + sequenceHint).toString().takeLast(4)
        return "ORD-$day-$suffix"
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == delimiter && !inQuotes -> {
                    result.add(current.toString().trim())
                    current.clear()
                }
                else -> current.append(ch)
            }
            i++
        }
        result.add(current.toString().trim())
        return result
    }

    private fun detectDelimiter(headerLine: String): Char {
        val tabCount = headerLine.count { it == '\t' }
        val semiCount = headerLine.count { it == ';' }
        val commaCount = headerLine.count { it == ',' }
        return when {
            tabCount >= semiCount && tabCount >= commaCount && tabCount > 0 -> '\t'
            semiCount > commaCount -> ';'
            else -> ','
        }
    }

    fun parseServicesCsv(rawText: String): List<ServiceItem> {
        val clean = rawText.removePrefix("\uFEFF").trim()
        if (clean.isBlank()) return emptyList()
        val lines = clean.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()

        val delimiter = detectDelimiter(lines.first())
        val firstCells = splitCsvLine(lines.first(), delimiter).map { it.lowercase() }
        val hasHeader = firstCells.any {
            it.contains("name") || it.contains("اسم") || it.contains("الخدمة") || it.contains("سعر") || it.contains("price")
        }

        val headerIndexMap: Map<String, Int> = if (hasHeader) {
            buildMap {
                firstCells.forEachIndexed { idx, col ->
                    when {
                        col.contains("الاسم") || col.contains("اسم") || col == "name" || col == "service" -> put("name", idx)
                        col.contains("تصنيف") || col == "category" -> put("category", idx)
                        col.contains("وصف") || col == "description" -> put("description", idx)
                        col.contains("شراء") || col.contains("تكلفة") || col.contains("buy") || col.contains("cost") -> put("buy", idx)
                        col.contains("أقل") || col.contains("حد") || col.contains("min") -> put("min", idx)
                        col.contains("بيع") || col.contains("سعر") || col.contains("sell") || col == "price" -> put("sell", idx)
                        col.contains("تنفيذ") || col.contains("مدة") || col.contains("execution") -> put("execution", idx)
                        col.contains("ضمان") && !col.contains("شروط") || col == "warranty" -> put("warranty", idx)
                        col.contains("شروط") || col.contains("terms") -> put("terms", idx)
                        col.contains("كمية") || col.contains("مخزون") || col == "stock" || col == "qty" -> put("qty", idx)
                        col.contains("متوفر") || col.contains("حالة") || col == "available" -> put("available", idx)
                        col.contains("مطلوب") || col.contains("required") -> put("required", idx)
                        col.contains("ملاحظ") || col == "notes" -> put("notes", idx)
                    }
                }
            }
        } else {
            emptyMap()
        }

        val dataLines = if (hasHeader) lines.drop(1) else lines
        return dataLines.mapNotNull { line ->
            val cols = splitCsvLine(line, delimiter)
            fun col(key: String, fallbackIdx: Int): String {
                val idx = headerIndexMap[key] ?: fallbackIdx
                return cols.getOrNull(idx)?.trim().orEmpty()
            }
            val name = col("name", 0)
            if (name.isBlank()) return@mapNotNull null
            val category = col("category", 1).ifBlank { "خدمات عامة" }
            val buyPrice = col("buy", 2).replace(Regex("[^0-9.]"), "").toDoubleOrNull() ?: 0.0
            val sellPrice = col("sell", 3).replace(Regex("[^0-9.]"), "").toDoubleOrNull() ?: buyPrice
            val minAllowed = col("min", 4).replace(Regex("[^0-9.]"), "").toDoubleOrNull() ?: sellPrice
            val executionTime = col("execution", 5)
            val warranty = col("warranty", 6)
            val terms = col("terms", 7)
            val qty = col("qty", 8).replace(Regex("[^0-9]"), "").toIntOrNull() ?: 99
            val availRaw = col("available", 9).lowercase()
            val available = when {
                availRaw.contains("غير") || availRaw == "false" || availRaw == "0" || availRaw == "no" || availRaw == "لا" -> false
                else -> true
            }
            val description = col("description", 10)
            val requiredInfo = col("required", 11)
            val notes = col("notes", 12)

            ServiceItem(
                name = name.take(200),
                category = category.take(100),
                description = description.take(2000),
                buyPrice = buyPrice.coerceAtLeast(0.0),
                sellPrice = sellPrice.coerceAtLeast(0.0),
                minAllowedPrice = minAllowed.coerceAtLeast(0.0).coerceAtMost(sellPrice.coerceAtLeast(0.0)),
                profit = calculateProfit(buyPrice, sellPrice),
                executionTime = executionTime.take(200),
                warrantyDuration = warranty.take(200),
                warrantyTerms = terms.take(1000),
                stockQty = qty.coerceAtLeast(0),
                available = available,
                requiredInfo = requiredInfo.take(1000),
                notes = notes.take(1000)
            )
        }
    }

    fun parseKnowledgeFromTextOrCsv(fileName: String, rawText: String): List<KnowledgeItem> {
        val clean = rawText.removePrefix("\uFEFF").trim()
        if (clean.isBlank()) return emptyList()
        val isCsvOrTsv = fileName.endsWith(".csv", ignoreCase = true) ||
            fileName.endsWith(".tsv", ignoreCase = true) ||
            clean.lines().take(3).all { it.contains(",") || it.contains("\t") || it.contains(";") }

        if (isCsvOrTsv) {
            val lines = clean.lines().filter { it.isNotBlank() }
            if (lines.isNotEmpty()) {
                val delim = detectDelimiter(lines.first())
                val maybeHeader = lines.first().lowercase()
                val startIdx = if (maybeHeader.contains("title") || maybeHeader.contains("سؤال") || maybeHeader.contains("عنوان")) 1 else 0
                val parsed = lines.drop(startIdx).mapNotNull { line ->
                    val cols = splitCsvLine(line, delim)
                    val title = cols.getOrNull(0).orEmpty()
                    val content = cols.getOrNull(1).orEmpty().ifBlank { title }
                    val answer = cols.getOrNull(2).orEmpty()
                    if (title.isBlank()) return@mapNotNull null
                    KnowledgeItem(
                        title = title.take(200),
                        content = content.take(4000),
                        answer = answer.take(4000),
                        category = KnowledgeCategory.FAQ.name,
                        active = true
                    )
                }
                if (parsed.isNotEmpty()) return parsed
            }
        }

        // Plain text / Q&A paragraphs separated by blank lines
        val blocks = clean.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotBlank() }
        if (blocks.size > 1) {
            return blocks.take(60).mapIndexed { idx, block ->
                val blockLines = block.lines().map { it.trim() }.filter { it.isNotBlank() }
                val title = blockLines.firstOrNull()?.take(160) ?: "معلومة مستوردة ${idx + 1}"
                val rest = blockLines.drop(1).joinToString("\n").ifBlank { block }
                KnowledgeItem(
                    title = title,
                    content = rest.take(4000),
                    answer = if (blockLines.size > 1) rest.take(4000) else "",
                    category = KnowledgeCategory.INSTRUCTIONS.name,
                    active = true
                )
            }
        }

        return listOf(
            KnowledgeItem(
                title = fileName.ifBlank { "ملف تدريب مستورد" }.take(200),
                content = clean.take(4000),
                category = KnowledgeCategory.INSTRUCTIONS.name,
                active = true
            )
        )
    }

    private fun csvEscape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun exportServicesCsv(services: List<ServiceItem>): String {
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("الاسم,التصنيف,سعر الشراء,سعر البيع,أقل سعر,الربح,مدة التنفيذ,الضمان,شروط الضمان,الكمية,متوفر,الوصف")
        services.forEach { s ->
            sb.appendLine(
                listOf(
                    csvEscape(s.name),
                    csvEscape(s.category),
                    s.buyPrice.toString(),
                    s.sellPrice.toString(),
                    s.minAllowedPrice.toString(),
                    calculateProfit(s.buyPrice, s.sellPrice).toString(),
                    csvEscape(s.executionTime),
                    csvEscape(s.warrantyDuration),
                    csvEscape(s.warrantyTerms),
                    s.stockQty.toString(),
                    if (s.available) "متوفر" else "غير متوفر",
                    csvEscape(s.description)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun exportOrdersCsv(orders: List<OrderRecord>): String {
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("رقم الطلب,اسم العميل,رقم الجوال,الخدمة,سعر الشراء,سعر البيع النهائي,الربح,طريقة الدفع,الحالة,الملاحظات")
        orders.forEach { o ->
            sb.appendLine(
                listOf(
                    csvEscape(o.orderNumber),
                    csvEscape(o.customerName),
                    csvEscape(o.customerPhone),
                    csvEscape(o.serviceName),
                    o.buyPrice.toString(),
                    o.finalSellPrice.toString(),
                    o.profit.toString(),
                    csvEscape(o.paymentMethodName),
                    csvEscape(o.statusEnum().arabicLabel),
                    csvEscape(o.staffNotes)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun exportCustomersCsv(customers: List<Customer>): String {
        val sb = StringBuilder("\uFEFF")
        sb.appendLine("الاسم,رقم الهاتف,الحالة,التصنيف,عدد الرسائل,عدد الطلبات,إجمالي الإنفاق,الملاحظات")
        customers.forEach { c ->
            sb.appendLine(
                listOf(
                    csvEscape(c.displayName),
                    csvEscape(c.phoneNumber),
                    csvEscape(c.statusEnum().arabicLabel),
                    csvEscape(c.tierEnum().arabicLabel),
                    c.messageCount.toString(),
                    c.totalOrdersCount.toString(),
                    c.totalSpent.toString(),
                    csvEscape(c.adminNotes)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun exportProfitReportCsv(orders: List<OrderRecord>, suppliers: List<Supplier>): String {
        val sb = StringBuilder("\uFEFF")
        val completed = orders.filter { it.statusEnum() != OrderStatus.CANCELLED }
        val totalSales = completed.sumOf { it.finalSellPrice }
        val totalCost = completed.sumOf { it.buyPrice }
        val totalProfit = completed.sumOf { it.profit }
        sb.appendLine("ملخص تقرير الأرباح")
        sb.appendLine("إجمالي المبيعات,$totalSales")
        sb.appendLine("إجمالي التكلفة,$totalCost")
        sb.appendLine("صافي الأرباح,$totalProfit")
        sb.appendLine("عدد الطلبات,${completed.size}")
        sb.appendLine()
        sb.appendLine("الخدمة,المورد,سعر الشراء,سعر البيع,الربح,الحالة")
        completed.forEach { o ->
            sb.appendLine(
                listOf(
                    csvEscape(o.serviceName),
                    csvEscape(o.supplierName),
                    o.buyPrice.toString(),
                    o.finalSellPrice.toString(),
                    o.profit.toString(),
                    csvEscape(o.statusEnum().arabicLabel)
                ).joinToString(",")
            )
        }
        if (suppliers.isNotEmpty()) {
            sb.appendLine()
            sb.appendLine("المورد,التواصل,الخدمات,عدد الطلبات")
            suppliers.forEach { sup ->
                sb.appendLine(
                    listOf(
                        csvEscape(sup.name),
                        csvEscape(sup.contactInfo),
                        csvEscape(sup.servicesSummary),
                        sup.totalOrders.toString()
                    ).joinToString(",")
                )
            }
        }
        return sb.toString()
    }

    fun buildWorkspaceBackupJson(
        services: List<ServiceItem>,
        subscriptions: List<SubscriptionPlan>,
        paymentMethods: List<PaymentMethodConfig>,
        suppliers: List<Supplier>,
        knowledgeItems: List<KnowledgeItem>
    ): String {
        val root = JSONObject()
        root.put("version", 2)
        root.put("exportedAt", System.currentTimeMillis())

        root.put("services", JSONArray().apply {
            services.forEach { s ->
                put(JSONObject().apply {
                    put("name", s.name)
                    put("category", s.category)
                    put("description", s.description)
                    put("buyPrice", s.buyPrice)
                    put("sellPrice", s.sellPrice)
                    put("minAllowedPrice", s.minAllowedPrice)
                    put("executionTime", s.executionTime)
                    put("warrantyDuration", s.warrantyDuration)
                    put("warrantyTerms", s.warrantyTerms)
                    put("stockQty", s.stockQty)
                    put("available", s.available)
                    put("supplierName", s.supplierName)
                    put("requiredInfo", s.requiredInfo)
                    put("notes", s.notes)
                })
            }
        })

        root.put("subscriptions", JSONArray().apply {
            subscriptions.forEach { sub ->
                put(JSONObject().apply {
                    put("name", sub.name)
                    put("company", sub.company)
                    put("planType", sub.planType)
                    put("duration", sub.duration)
                    put("buyPrice", sub.buyPrice)
                    put("sellPrice", sub.sellPrice)
                    put("minAllowedPrice", sub.minAllowedPrice)
                    put("features", sub.features)
                    put("deliveryMethod", sub.deliveryMethod)
                    put("activationTime", sub.activationTime)
                    put("warrantyDuration", sub.warrantyDuration)
                    put("warrantyTerms", sub.warrantyTerms)
                    put("available", sub.available)
                    put("supplierInfo", sub.supplierInfo)
                })
            }
        })

        root.put("paymentMethods", JSONArray().apply {
            paymentMethods.forEach { pm ->
                put(JSONObject().apply {
                    put("name", pm.name)
                    put("methodType", pm.methodType)
                    put("accountNumber", pm.accountNumber)
                    put("beneficiaryName", pm.beneficiaryName)
                    put("instructions", pm.instructions)
                    put("enabled", pm.enabled)
                })
            }
        })

        root.put("suppliers", JSONArray().apply {
            suppliers.forEach { sup ->
                put(JSONObject().apply {
                    put("name", sup.name)
                    put("contactInfo", sup.contactInfo)
                    put("servicesSummary", sup.servicesSummary)
                    put("defaultBuyPriceInfo", sup.defaultBuyPriceInfo)
                    put("executionTime", sup.executionTime)
                    put("warrantySummary", sup.warrantySummary)
                    put("notes", sup.notes)
                    put("active", sup.active)
                })
            }
        })

        root.put("knowledgeItems", JSONArray().apply {
            knowledgeItems.forEach { k ->
                put(JSONObject().apply {
                    put("title", k.title)
                    put("content", k.content)
                    put("answer", k.answer)
                    put("category", k.category)
                    put("active", k.active)
                })
            }
        })
        return root.toString(2)
    }

    data class ParsedWorkspaceBackup(
        val services: List<ServiceItem>,
        val subscriptions: List<SubscriptionPlan>,
        val paymentMethods: List<PaymentMethodConfig>,
        val suppliers: List<Supplier>,
        val knowledgeItems: List<KnowledgeItem>
    )

    fun parseWorkspaceBackupJson(jsonString: String): ParsedWorkspaceBackup {
        val root = JSONObject(jsonString)
        val servicesArr = root.optJSONArray("services") ?: JSONArray()
        val subsArr = root.optJSONArray("subscriptions") ?: JSONArray()
        val pmArr = root.optJSONArray("paymentMethods") ?: JSONArray()
        val supArr = root.optJSONArray("suppliers") ?: JSONArray()
        val kbArr = root.optJSONArray("knowledgeItems") ?: JSONArray()

        val services = buildList {
            for (i in 0 until servicesArr.length()) {
                val o = servicesArr.optJSONObject(i) ?: continue
                val buy = o.optDouble("buyPrice", 0.0)
                val sell = o.optDouble("sellPrice", 0.0)
                add(
                    ServiceItem(
                        name = o.optString("name"),
                        category = o.optString("category", "عام"),
                        description = o.optString("description"),
                        buyPrice = buy,
                        sellPrice = sell,
                        minAllowedPrice = o.optDouble("minAllowedPrice", sell),
                        profit = calculateProfit(buy, sell),
                        executionTime = o.optString("executionTime"),
                        warrantyDuration = o.optString("warrantyDuration"),
                        warrantyTerms = o.optString("warrantyTerms"),
                        stockQty = o.optInt("stockQty", 99),
                        available = o.optBoolean("available", true),
                        supplierName = o.optString("supplierName"),
                        requiredInfo = o.optString("requiredInfo"),
                        notes = o.optString("notes")
                    )
                )
            }
        }.filter { it.name.isNotBlank() }

        val subs = buildList {
            for (i in 0 until subsArr.length()) {
                val o = subsArr.optJSONObject(i) ?: continue
                val sell = o.optDouble("sellPrice", 0.0)
                add(
                    SubscriptionPlan(
                        name = o.optString("name"),
                        company = o.optString("company", "Digital"),
                        planType = o.optString("planType", "اشتراك"),
                        duration = o.optString("duration", "شهر"),
                        buyPrice = o.optDouble("buyPrice", 0.0),
                        sellPrice = sell,
                        minAllowedPrice = o.optDouble("minAllowedPrice", sell),
                        features = o.optString("features"),
                        deliveryMethod = o.optString("deliveryMethod"),
                        activationTime = o.optString("activationTime"),
                        warrantyDuration = o.optString("warrantyDuration"),
                        warrantyTerms = o.optString("warrantyTerms"),
                        available = o.optBoolean("available", true),
                        supplierInfo = o.optString("supplierInfo")
                    )
                )
            }
        }.filter { it.name.isNotBlank() }

        val payments = buildList {
            for (i in 0 until pmArr.length()) {
                val o = pmArr.optJSONObject(i) ?: continue
                add(
                    PaymentMethodConfig(
                        name = o.optString("name"),
                        methodType = o.optString("methodType", "OTHER"),
                        accountNumber = o.optString("accountNumber"),
                        beneficiaryName = o.optString("beneficiaryName"),
                        instructions = o.optString("instructions"),
                        enabled = o.optBoolean("enabled", true)
                    )
                )
            }
        }.filter { it.name.isNotBlank() && it.accountNumber.isNotBlank() }

        val suppliers = buildList {
            for (i in 0 until supArr.length()) {
                val o = supArr.optJSONObject(i) ?: continue
                add(
                    Supplier(
                        name = o.optString("name"),
                        contactInfo = o.optString("contactInfo"),
                        servicesSummary = o.optString("servicesSummary"),
                        defaultBuyPriceInfo = o.optString("defaultBuyPriceInfo"),
                        executionTime = o.optString("executionTime"),
                        warrantySummary = o.optString("warrantySummary"),
                        notes = o.optString("notes"),
                        active = o.optBoolean("active", true)
                    )
                )
            }
        }.filter { it.name.isNotBlank() }

        val kb = buildList {
            for (i in 0 until kbArr.length()) {
                val o = kbArr.optJSONObject(i) ?: continue
                add(
                    KnowledgeItem(
                        title = o.optString("title"),
                        content = o.optString("content"),
                        answer = o.optString("answer"),
                        category = o.optString("category", "GENERAL"),
                        active = o.optBoolean("active", true)
                    )
                )
            }
        }.filter { it.title.isNotBlank() && it.content.isNotBlank() }

        return ParsedWorkspaceBackup(services, subs, payments, suppliers, kb)
    }
}
