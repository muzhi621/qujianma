package com.example.pickupwidget.parser

/**
 * 纯 JVM 取件码解析引擎，不依赖 Android SDK，便于在 src/test 中直接回归。
 *
 * 重要：当前规则为「通用兜底模板」，仅用于跑通链路；
 * 真实规则需以用户提供的脱敏短信/通知样本校准后更新 REGEX_RULES 与单元测试。
 */
object PickupParser {

    data class ParseResult(
        val code: String,
        val station: String,
        val brand: String,
        val receivedAt: Long,
        val fingerprint: String,
        val matchedRule: String
    )

    private data class Rule(
        val name: String,
        val bodyRegex: Regex,
        val codeGroup: Int,
        val stationGroups: IntArray = intArrayOf()
    )

    /** 有明确引导词的高置信规则，优先于通用格式匹配 */
    private val REGEX_RULES = listOf(
        Rule(
            name = "guided_code_with_station",
            bodyRegex = Regex(
                "(?s).*?(?:取件码|提货码|开柜码|凭码|取货码)\\s*[：:是为]?\\s*[" +
                    "【\\[（(]?\\s*([0-9A-Za-z]{1,4}(?:[-—－][0-9A-Za-z]{1,4}){1,3})\\s*[】\\]）)]?" +
                    ".*?(?:【([^】]{2,16})】|([^，,。\\s]{2,12}(?:驿站|快递柜|柜|超市|代收点)))?"
            ),
            codeGroup = 1,
            stationGroups = intArrayOf(3, 2)
        ),
        Rule(
            name = "single_token_code_with_context",
            bodyRegex = Regex(
                "(?s)(?:取件码|提货码|开柜码|凭码)[^0-9A-Za-z]{0,8}" +
                    "([0-9A-Za-z]{1,4}(?:[-—－][0-9A-Za-z]{1,4}){1,3})"
            ),
            codeGroup = 1
        )
    )

    /** 通用兜底：仅在正文中出现「取件/驿站/快递柜/包裹」等强上下文时启用 */
    private val GENERIC_CODE_REGEX = Regex(
        "\\b([0-9]{1,3}(?:-[0-9]{1,3}){2}(?:-[0-9]{2,5})?|[0-9]{1,3}-[0-9]{1,3}-[A-Z][0-9]{1,3})\\b"
    )

    private val STATION_REGEX = Regex(
        "([\\u4e00-\\u9fa50-9A-Za-z]{2,12}(?:驿站|快递柜|超市|代收点|生活))|" +
            "【([^】]{2,16}(?:驿站|快递柜|柜|超市|代收点|生活))】"
    )

    /** 明显非取件短信：验证码、营销、账单，避免误报 */
    private val NEGATIVE_KEYWORDS = listOf(
        "验证码", "校验码", "登录码", "注册码", "密码重置", "还款", "账单", "余额",
        "优惠", "满减", "领券", "退款", "退货成功", "已发货", "正在派送", "揽收"
    )

    private val PICKUP_CONTEXT_KEYWORDS = listOf(
        "取件码", "提货码", "开柜码", "取货码", "凭码", "驿站", "快递柜", "丰巢",
        "兔喜", "代收", "已到站", "已到达", "已入柜", "投递至", "待取件"
    )

    private val BRAND_KEYWORDS = linkedMapOf(
        "菜鸟" to listOf("菜鸟", "驿站", "cainiao"),
        "丰巢" to listOf("丰巢", "fcbox"),
        "兔喜" to listOf("兔喜"),
        "拼多多" to listOf("拼多多", "pdd"),
        "淘宝" to listOf("淘宝", "菜鸟裹裹", "taobao"),
        "京东" to listOf("京东", "jd.com", "京东配送"),
        "韵达" to listOf("韵达"),
        "圆通" to listOf("圆通"),
        "中通" to listOf("中通"),
        "申通" to listOf("申通"),
        "顺丰" to listOf("顺丰", "丰巢")
    )

    fun isLikelyPickupNotice(sender: String?, body: String): Boolean {
        if (body.isBlank()) return false
        if (NEGATIVE_KEYWORDS.any { body.contains(it, ignoreCase = true) }) return false
        return PICKUP_CONTEXT_KEYWORDS.any { body.contains(it, ignoreCase = true) }
    }

    fun parse(sender: String?, body: String, receivedAt: Long): ParseResult? {
        if (!isLikelyPickupNotice(sender, body)) return null

        var code: String? = null
        var matchedRule = "none"
        var stationFromRule: String? = null

        for (rule in REGEX_RULES) {
            val match = rule.bodyRegex.find(body) ?: continue
            val candidate = match.groupValues.getOrNull(rule.codeGroup)?.replace('—', '-')?.replace('－', '-')
            if (!candidate.isNullOrBlank()) {
                code = candidate
                matchedRule = rule.name
                stationFromRule = rule.stationGroups.toList()
                    .mapNotNull { idx ->
                        match.groupValues.getOrNull(idx)?.takeIf { value -> value.isNotBlank() }
                    }
                    .firstOrNull()
                break
            }
        }

        if (code == null) {
            code = GENERIC_CODE_REGEX.find(body)?.groupValues?.getOrNull(1)
            matchedRule = "generic_code"
        }

        if (code == null) return null
        code = code!!.uppercase()

        val station = stationFromRule
            ?: STATION_REGEX.find(body)?.let { m ->
                m.groupValues.getOrNull(1)?.takeIf { it.isNotBlank() }
                    ?: m.groupValues.getOrNull(2)?.takeIf { it.isNotBlank() }
            }
            ?: "未知驿站"

        val brand = detectBrand(sender, body)
        val fingerprint = fingerprintOf(code, station)

        return ParseResult(
            code = code,
            station = station,
            brand = brand,
            receivedAt = receivedAt,
            fingerprint = fingerprint,
            matchedRule = matchedRule
        )
    }

    /** 指纹仅用于同码同驿站去重，不保存原始短信正文 */
    private fun fingerprintOf(code: String, station: String): String {
        val normalizedStation = station.trim().replace(Regex("\\s+"), "")
        return "$code|$normalizedStation"
    }

    private fun detectBrand(sender: String?, body: String): String {
        val haystack = ((sender ?: "") + " " + body).lowercase()
        for ((brand, keywords) in BRAND_KEYWORDS) {
            if (keywords.any { haystack.contains(it.lowercase()) }) return brand
        }
        return "其他"
    }
}
