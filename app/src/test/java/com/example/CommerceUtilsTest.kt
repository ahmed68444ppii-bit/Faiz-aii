package com.example

import com.example.data.model.KnowledgeCategory
import com.example.data.model.KnowledgeItem
import com.example.data.model.PaymentMethodConfig
import com.example.data.model.ServiceItem
import com.example.data.model.SubscriptionPlan
import com.example.data.model.Supplier
import com.example.data.util.BusinessCommerceUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CommerceUtilsTest {

    @Test
    fun calculateProfit_computesExactDifferenceRounded() {
        assertEquals(35.5, BusinessCommerceUtils.calculateProfit(14.5, 50.0), 0.001)
        assertEquals(-5.0, BusinessCommerceUtils.calculateProfit(25.0, 20.0), 0.001)
    }

    @Test
    fun clampNegotiatedPrice_neverDropsBelowMinOrDiscountCap() {
        // Sell = 100, minAllowed = 80, maxDiscount = 15% => floor = 85
        val clamped = BusinessCommerceUtils.clampNegotiatedPrice(
            proposedPrice = 60.0,
            sellPrice = 100.0,
            minAllowedPrice = 80.0,
            maxDiscountPercent = 15
        )
        assertEquals(85.0, clamped, 0.001)

        // Proposing above sellPrice caps at sellPrice
        val cappedHigh = BusinessCommerceUtils.clampNegotiatedPrice(
            proposedPrice = 120.0,
            sellPrice = 100.0,
            minAllowedPrice = 70.0,
            maxDiscountPercent = 20
        )
        assertEquals(100.0, cappedHigh, 0.001)
    }

    @Test
    fun buildDynamicWelcomeMessage_substitutesBusinessName() {
        val welcome = BusinessCommerceUtils.buildDynamicWelcomeMessage(
            template = "",
            businessName = "متجر النخبة الرقمي"
        )
        assertTrue(welcome.contains("متجر النخبة الرقمي"))
        assertFalse(welcome.contains("[اسم النشاط]"))
    }

    @Test
    fun parseAndExportServicesCsv_roundTripsArabicColumns() {
        val csvInput = """
            الاسم,التصنيف,سعر الشراء,سعر البيع,أقل سعر,مدة التنفيذ,الضمان,شروط الضمان,الكمية,متوفر
            تصميم شعار احترافي,التصميم,20,50,40,24 ساعة,لا يوجد,لا يوجد,10,متوفر
            اشتراك شهري,اشتراكات,10,25,20,فوري,شهر,عدم تغيير كلمة المرور,5,غير متوفر
        """.trimIndent()

        val parsed = BusinessCommerceUtils.parseServicesCsv(csvInput)
        assertEquals(2, parsed.size)
        assertEquals("تصميم شعار احترافي", parsed[0].name)
        assertEquals(20.0, parsed[0].buyPrice, 0.001)
        assertEquals(50.0, parsed[0].sellPrice, 0.001)
        assertEquals(30.0, parsed[0].profit, 0.001)
        assertTrue(parsed[0].available)
        assertFalse(parsed[1].available)

        val exported = BusinessCommerceUtils.exportServicesCsv(parsed)
        assertTrue(exported.contains("تصميم شعار احترافي"))
        assertTrue(exported.contains("30.0"))
    }

    @Test
    fun workspaceBackupJson_roundTripsAllCatalogCollections() {
        val services = listOf(
            ServiceItem(
                name = "خدمة برمجة",
                category = "تقنية",
                buyPrice = 100.0,
                sellPrice = 200.0,
                minAllowedPrice = 160.0
            )
        )
        val subs = listOf(
            SubscriptionPlan(
                name = "ChatGPT Plus",
                company = "OpenAI",
                planType = "رسمي",
                duration = "شهر",
                buyPrice = 70.0,
                sellPrice = 95.0,
                minAllowedPrice = 85.0
            )
        )
        val payments = listOf(
            PaymentMethodConfig(
                name = "ون كاش",
                methodType = "ONECASH",
                accountNumber = "771234567",
                beneficiaryName = "مؤسسة الأمل",
                enabled = true
            )
        )
        val suppliers = listOf(
            Supplier(name = "مورد رئيسي", contactInfo = "770000000")
        )
        val kb = listOf(
            KnowledgeItem(
                title = "ما هو وقت العمل؟",
                content = "من 9 صباحاً حتى 10 مساءً",
                answer = "نعمل يومياً من 9 صباحاً حتى 10 مساءً",
                category = KnowledgeCategory.HOURS.name
            )
        )

        val json = BusinessCommerceUtils.buildWorkspaceBackupJson(
            services = services,
            subscriptions = subs,
            paymentMethods = payments,
            suppliers = suppliers,
            knowledgeItems = kb
        )
        val restored = BusinessCommerceUtils.parseWorkspaceBackupJson(json)

        assertEquals(1, restored.services.size)
        assertEquals("خدمة برمجة", restored.services[0].name)
        assertEquals(100.0, restored.services[0].profit, 0.001)
        assertEquals(1, restored.subscriptions.size)
        assertEquals("ChatGPT Plus", restored.subscriptions[0].name)
        assertEquals(1, restored.paymentMethods.size)
        assertEquals("ون كاش", restored.paymentMethods[0].name)
        assertEquals(1, restored.suppliers.size)
        assertEquals(1, restored.knowledgeItems.size)
    }

    @Test
    fun assistantSettings_defaultsToDetailedAndDialectalHandoffKeywords() {
        val settings = com.example.data.model.AssistantSettings()
        assertEquals(com.example.data.model.ReplyLength.DETAILED.name, settings.replyLength)
        assertTrue(settings.handoffKeywords.contains("كشيني"))
        assertTrue(settings.handoffKeywords.contains("طلبني"))
    }

    @Test
    fun buildSystemInstruction_enforcesPatientAntiCutoffAndNeverLeaksBuyPrice() {
        val engine = com.example.data.ai.FaizAiEngine()
        val prompt = engine.buildSystemInstruction(
            businessProfile = com.example.data.model.BusinessProfile(
                ownerName = "أحمد",
                businessName = "متجر النخبة"
            ),
            knowledgeItems = emptyList(),
            settings = com.example.data.model.AssistantSettings(),
            customerName = "محمد",
            services = listOf(
                ServiceItem(
                    name = "تصميم هوية",
                    category = "التصميم",
                    buyPrice = 123.45,
                    sellPrice = 250.0,
                    minAllowedPrice = 210.0,
                    profit = 126.55,
                    supplierName = "مورد سري جداً"
                )
            )
        )

        assertTrue(prompt.contains("أحمد"))
        assertTrue(prompt.contains("ممنوع منعاً باتاً إغلاق المحادثة"))
        assertTrue(prompt.contains("نشر وتوضيح أبرز المنتجات"))
        assertTrue(prompt.contains("تصميم هوية"))
        assertTrue(prompt.contains("250.0"))
        assertFalse(prompt.contains("123.45"))
        assertFalse(prompt.contains("126.55"))
        assertFalse(prompt.contains("مورد سري جداً"))
    }
}
