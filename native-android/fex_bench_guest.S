/* SPDX-License-Identifier: GPL-2.0-or-later
 * Original, freestanding i386 code exercises the actual guest engines.
 * Every named section is loaded at the benchmark's test address; no imports.
 */
.code32
.section .bench_integer,"ax"
movl $0x12345678,%eax
movl $1000000,%ecx
xorl %ebx,%ebx
1:
movl %eax,%edx
shll $13,%edx
xorl %edx,%eax
movl %eax,%edx
shrl $17,%edx
xorl %edx,%eax
movl %eax,%edx
shll $5,%edx
xorl %edx,%eax
testl $1,%eax
jz 2f
addl %eax,%ebx
2:
decl %ecx
jnz 1b
movl %ebx,0x600000

.section .bench_x87,"ax"
fldz
movl $200000,%ecx
1:
fldl 0x600000
fmull 0x600008
faddl 0x600010
faddp %st,%st(1)
decl %ecx
jnz 1b
fstpl 0x600018

.section .bench_sse,"ax"
movaps 0x600000,%xmm4
movaps 0x600010,%xmm5
movl $64,%ebx
1:
movl $0x601000,%esi
movl $0x611000,%edi
movl $4096,%ecx
2:
movaps (%esi),%xmm0
mulps %xmm4,%xmm0
addps %xmm5,%xmm0
movaps %xmm0,(%edi)
addl $16,%esi
addl $16,%edi
decl %ecx
jnz 2b
decl %ebx
jnz 1b

.section .bench_copy,"ax"
cld
movl $64,%ebx
1:
movl $0x601000,%esi
movl $0x611000,%edi
movl $16384,%ecx
rep movsl
decl %ebx
jnz 1b

.section .bench_gate,"ax"
xorl %eax,%eax
movl $100000,%ecx
movl $0x800000,%edx
1:
call *%edx
decl %ecx
jnz 1b
movl %eax,0x600000
