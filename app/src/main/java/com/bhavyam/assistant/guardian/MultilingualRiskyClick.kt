package com.bhavyam.assistant.guardian

import java.util.Locale

/**
 * Multilingual detection of risky click targets (delete, pay, purchase, send, sign out, etc.)
 * across 12+ languages plus Hindi (Devanagari) and Hinglish terms.
 *
 * Ported to Kotlin under the GNU Affero General Public License v3.0 (AGPL-3.0) from
 * KenKaiii/Roamies (commit ce779ad68899a3ce0b17afbecf060a8f7885177e):
 *   - showcase/tauri/sidecar/safety.mjs (RISKY_CLICK, isRiskyClick, riskyKind)
 *
 * Extended with Hindi/Hinglish keywords for BHAVYAM.
 * Owner-approved for personal build.
 * Full license: licenses/ROAMIES_AGPL3_LICENSE.txt
 */
object MultilingualRiskyClick {

    private val latinTerms = listOf(
        // English
        "delete", "remove", "erase", "destroy", "wipe", "reset", "deactivate",
        "close (?:my |your )?account",
        "cancel (?:my |your |the )?(?:subscription|plan|membership|account|order)",
        "unsubscribe", "pay", "purchase", "buy", "place (?:the |your )?order",
        "checkout", "check out", "confirm (?:payment|order|purchase|transfer)",
        "send", "transfer", "withdraw", "uninstall", "empty trash", "discard",
        "sign out", "log out", "logout", "format", "revoke", "publish",
        // Spanish
        "eliminar", "borrar", "pagar", "comprar", "enviar", "cerrar sesi[oó]n",
        // French
        "supprimer", "effacer", "payer", "acheter", "envoyer",
        "se d[eé]connecter", "d[eé]connexion",
        // German
        "l[oö]schen", "entfernen", "bezahlen", "kaufen", "senden", "abmelden",
        // Portuguese
        "excluir", "apagar", "terminar sess[aã]o",
        // Italian
        "elimina", "cancella", "paga", "acquista", "invia", "esci",
        // Dutch
        "verwijderen", "betalen", "kopen", "verzenden", "uitloggen", "afmelden",
        // Malay / Indonesian
        "padam", "hapus", "bayar", "beli", "hantar", "kirim", "log keluar", "nyahlanggan",
        // Hinglish (BHAVYAM extension)
        "bhejo", "bhejna", "hatao", "hataye", "mitao", "khareedo", "kharido", "bhugtan", "chuka"
    ).joinToString("|")

    private val cjkAndDevanagariTerms = listOf(
        // Chinese (Simplified / Traditional)
        "删除", "刪除", "移除", "清空", "支付", "付款", "购买", "購買", "发送", "發送", "退出登录", "登出", "注销",
        // Japanese
        "削除", "消去", "支払", "購入", "送信", "ログアウト", "退会",
        // Korean
        "삭제", "결제", "구매", "전송", "보내기", "로그아웃",
        // Hindi Devanagari (BHAVYAM extension)
        "हटाएं", "हटाओ", "मिटाएं", "डिलीट", "भेजें", "भेजो", "खरीदें", "खरीदो", "भुगतान", "पे करें", "रद्द"
    ).joinToString("|")

    val RISKY_CLICK: Regex = Regex(
        "(?:^|[^\\p{L}])($latinTerms)(?![\\p{L}])|$cjkAndDevanagariTerms",
        setOf(RegexOption.IGNORE_CASE)
    )

    fun isRiskyClick(label: String?): Boolean =
        !label.isNullOrBlank() && RISKY_CLICK.containsMatchIn(label)

    /** Returns normalized matched keyword (e.g. "Delete post" -> "delete", "删除" -> "删除"), or null if safe. */
    fun riskyKind(label: String?): String? {
        if (label.isNullOrBlank()) return null
        val m = RISKY_CLICK.find(label) ?: return null
        val captured = m.groupValues.getOrNull(1).orEmpty().ifEmpty { m.value }
        return captured.lowercase(Locale.ROOT).replace(Regex("\\s+"), " ").trim()
    }
}
