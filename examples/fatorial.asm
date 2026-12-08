; Jaca -> x86-64 NASM (Linux syscalls)
default rel
global _start

section .bss
V0: resq 1
V1: resq 1
T0: resq 1
T1: resq 1
T2: resq 1
jaca_output_buffer: resb 32

section .text
_start:
	mov rax, 5 ; literal
	mov [rel V0], rax ; atribui n
	mov rax, 1 ; literal
	mov [rel V1], rax ; atribui f
.Ljaca_0:
	mov rax, [rel V0] ; le n
	mov [rel T0], rax
	mov rax, 1 ; literal
	mov rcx, rax
	mov rax, [rel T0]
	cmp rax, rcx
	setg al
	movzx rax, al
	test rax, rax
	jz .Ljaca_1
	mov rax, [rel V1] ; le f
	mov [rel T1], rax
	mov rax, [rel V0] ; le n
	imul rax, [rel T1]
	mov [rel V1], rax ; atribui f
	mov rax, [rel V0] ; le n
	mov [rel T2], rax
	mov rax, 1 ; literal
	mov rcx, rax
	mov rax, [rel T2]
	sub rax, rcx
	mov [rel V0], rax ; atribui n
	jmp .Ljaca_0
.Ljaca_1:
	mov rax, [rel V1] ; le f
	call jaca_print_int
	mov eax, 60
	xor edi, edi
	syscall

jaca_print_int:
	lea rsi, [rel jaca_output_buffer + 31]
	mov byte [rsi], 10
	xor r8d, r8d
	test rax, rax
	jns .Ljaca_print_magnitude_ready
	mov r8d, 1
	neg rax
.Ljaca_print_magnitude_ready:
	mov ebx, 10
.Ljaca_print_digits:
	xor edx, edx
	div rbx
	add dl, '0'
	dec rsi
	mov [rsi], dl
	test rax, rax
	jnz .Ljaca_print_digits
	test r8d, r8d
	jz .Ljaca_print_write
	dec rsi
	mov byte [rsi], '-'
.Ljaca_print_write:
	lea rdx, [rel jaca_output_buffer + 32]
	sub rdx, rsi
	mov eax, 1
	mov edi, 1
	syscall
	ret

section .note.GNU-stack noalloc noexec nowrite progbits
