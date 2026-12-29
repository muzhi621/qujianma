package com.example.pickupwidget.parser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 仅验证解析引擎机制；所有文本均为构造的脱敏示例，
 * 真实规则需以用户提供的短信/通知样本校准后扩充。
 */
class PickupParserTest {

    private val now = 1_700_000_000_000L

    @Test
    fun parsesCainiaoStyleCode() {
        val body = "【菜鸟驿站】您的快件已到达XX驿站，取件码：12-9-1234，凭码取件，营业时间09:00-21:00。"
        val result = PickupParser.parse("1069****", body, now)
        assertNotNull(result)
        assertEquals("12-9-1234", result!!.code)
        assertEquals("菜鸟", result.brand)
    }

    @Test
    fun parsesFengchaoStyleCode() {
        val body = "【丰巢】取件码 8-13-5678，投递至XX快递柜，请及时取件。"
        val result = PickupParser.parse("1069****", body, now)
        assertNotNull(result)
        assertEquals("8-13-5678", result!!.code)
        assertEquals("丰巢", result.brand)
    }

    @Test
    fun parsesAlphanumericCode() {
        val body = "【XX驿站】109-A3-5011 已到站，凭取件码 109-A3-5011 领取。"
        val result = PickupParser.parse("1069****", body, now)
        assertNotNull(result)
        assertEquals("109-A3-5011", result!!.code)
    }

    @Test
    fun parsesGenericContextCode() {
        val body = "您的快递已到达，请凭取件码 2-3-2390 到XX驿站领取。"
        val result = PickupParser.parse("1069****", body, now)
        assertNotNull(result)
        assertEquals("2-3-2390", result!!.code)
    }

    @Test
    fun fingerprintIsStableForSameCodeAndStation() {
        val body = "【XX驿站】取件码：12-9-1234，请及时取件。"
        val a = PickupParser.parse("1069****", body, now)!!
        val b = PickupParser.parse("1069****", body, now + 60_000)!!
        assertEquals(a.fingerprint, b.fingerprint)
    }

    @Test
    fun ignoresVerificationCode() {
        val body = "【XX平台】您的验证码为 123456，5分钟内有效，请勿泄露。"
        assertNull(PickupParser.parse("1069****", body, now))
    }

    @Test
    fun ignoresMarketingSms() {
        val body = "【XX商城】限时满减优惠券已到账，点击查看商品详情。"
        assertNull(PickupParser.parse("1069****", body, now))
    }
}
