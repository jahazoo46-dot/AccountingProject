package ir.setarkhan.accounting.data

/** Canonical, validated physical layout of Setarkhan residential complex. */
object ComplexStructure {
    data class BlockSpec(val number: Int, val stairUnitCounts: List<Int>)
    val blocks: List<BlockSpec> = listOf(
        BlockSpec(1, listOf(8, 8)), BlockSpec(2, listOf(8, 8, 8)),
        BlockSpec(3, listOf(8, 8, 8)), BlockSpec(4, listOf(8, 8)),
        BlockSpec(5, listOf(8, 8, 8)), BlockSpec(6, listOf(8, 8)),
        BlockSpec(7, listOf(8, 8, 8)), BlockSpec(8, listOf(16, 16)),
        BlockSpec(9, listOf(8, 8))
    )
    val blockCount: Int get() = blocks.size
    val stairCount: Int get() = blocks.sumOf { it.stairUnitCounts.size }
    val unitCount: Int get() = blocks.sumOf { block -> block.stairUnitCounts.sum() }
    fun validate() {
        require(blocks.map { it.number } == (1..9).toList()) { "شماره بلوک‌ها باید از ۱ تا ۹ و بدون تکرار باشد." }
        require(blocks.all { it.stairUnitCounts.isNotEmpty() }) { "هر بلوک باید حداقل یک راه‌پله داشته باشد." }
        require(blocks.all { block -> block.stairUnitCounts.all { it > 0 } }) { "تعداد واحد راه‌پله باید مثبت باشد." }
        require(stairCount == 22) { "تعداد راه‌پله‌ها باید ۲۲ باشد." }
        require(unitCount == 192) { "تعداد واحدهای مجتمع باید ۱۹۲ باشد." }
    }
}
