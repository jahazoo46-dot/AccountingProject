import ir.setarkhan.accounting.data.ComplexStructure
fun main() {
    ComplexStructure.validate()
    check(ComplexStructure.blockCount == 9)
    check(ComplexStructure.stairCount == 22)
    check(ComplexStructure.unitCount == 192)
    check(ComplexStructure.blocks.single { it.number == 8 }.stairUnitCounts == listOf(16, 16))
    check(ComplexStructure.blocks.filter { it.number != 8 }.all { block -> block.stairUnitCounts.all { it == 8 } })
    println("PASS: complex structure (9 blocks, 22 stairs, 192 units; block 8 has two 16-unit stairs)")
}
