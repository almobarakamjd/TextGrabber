package com.oqod.textgrabber.capture

/**
 * قواعد صافية (بلا أي صنف من أندرويد) تحكم على محتوى مربع التحديد، لتُختبر
 * باختبارات وحدة على الحاسوب.
 *
 * سبب وجودها (v1.4.3): كان محلِّل المربع يعدّ العنصر النصي "داخل المربع" فقط
 * إن وقع مركزه فيه أو غطى المربع نصف مساحته. فمن حدّد سطرا أو كلمات من فقرة
 * طويلة (والفقرة كلها عنصر واحد) لم يُحسب له نص، فظهر له "نسخ OCR" و"صورة"
 * وحدهما مع أن المحدَّد حروف تقرؤها الواجهة مباشرة.
 */
object SelectionRules {

    /** أقل نسبة من مساحة المربع يغطيها عنصر نصي حتى يُعدّ محتواه نصا. */
    const val MIN_SELECTION_COVERAGE = 0.15f

    /**
     * هل يُعدّ العنصر النصي [node] من محتوى المربع [target]؟ يكفي واحد من:
     * مركز العنصر داخل المربع، أو نصف العنصر داخل المربع، أو أن يغطي العنصر
     * قدرا معتبرا من المربع نفسه (حالة التحديد من داخل فقرة طويلة).
     */
    fun isTextHit(node: Box, target: Box): Boolean {
        val left = maxOf(node.left, target.left)
        val top = maxOf(node.top, target.top)
        val right = minOf(node.right, target.right)
        val bottom = minOf(node.bottom, target.bottom)
        if (right <= left || bottom <= top) return false

        if (target.contains(node.centerX, node.centerY)) return true

        val overlap = (right - left).toLong() * (bottom - top)
        val nodeArea = (node.right - node.left).toLong() * node.height
        if (nodeArea > 0 && overlap * 2 >= nodeArea) return true

        val targetArea = (target.right - target.left).toLong() * target.height
        return targetArea > 0 && overlap >= targetArea * MIN_SELECTION_COVERAGE
    }

    /**
     * وضع النسخ المقترح: بلا نص واجهة ← OCR، ومع نص وصور (أو مساحة خالية
     * معتبرة قد تكون صورا مرسومة) ← مركب، وإلا ← نص.
     */
    fun decideMode(
        hasUiText: Boolean,
        hasImageRegions: Boolean,
        uncoveredRatio: Float,
        minUncoveredRatioForMixed: Float
    ): CopyMode = when {
        !hasUiText -> CopyMode.IMAGE
        hasImageRegions -> CopyMode.MIXED
        uncoveredRatio >= minUncoveredRatioForMixed -> CopyMode.MIXED
        else -> CopyMode.TEXT
    }

    /**
     * عنصر بلا نص لكن له وصف (`contentDescription`): يُقبل وصفه نصا فقط إن كان
     * عنصرا طرفيا من صنف عرض عام أو نصي. بهذا تُقرأ تطبيقات Flutter وCompose
     * التي تضع نصها في الوصف، ولا تُنسخ أوصاف الأزرار والأيقونات والصور.
     */
    fun acceptsDescriptionAsText(className: String?, childCount: Int): Boolean {
        if (childCount != 0 || className == null) return false
        return className == "android.view.View" || className.endsWith("TextView")
    }
}
