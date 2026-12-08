package parser.ast.compiler;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/** Tracks storage and runtime handlers for a single NASM compilation. */
public final class AssemblyContext {
    public static final String INPUT_ERROR_LABEL = "jaca_input_error";
    public static final String DIVISION_ERROR_LABEL = "jaca_division_error";

    private final Map<String, String> variables = new LinkedHashMap<>();
    private final Set<String> storage = new LinkedHashSet<>();
    private int temporaryCounter;
    private int labelCounter;
    private boolean printRoutineRequired;
    private boolean readRoutineRequired;
    private boolean inputErrorHandlerRequired;
    private boolean divisionErrorHandlerRequired;

    public String variable(String sourceName) {
        return variables.computeIfAbsent(sourceName, name -> reserve("V" + variables.size()));
    }

    public String temporary() {
        return reserve("T" + temporaryCounter++);
    }

    public String label() {
        return ".Ljaca_" + labelCounter++;
    }

    public void requirePrintRoutine() {
        printRoutineRequired = true;
    }

    public void requireReadRoutine() {
        readRoutineRequired = true;
    }

    public void requireInputErrorHandler() {
        inputErrorHandlerRequired = true;
    }

    public void requireDivisionErrorHandler() {
        divisionErrorHandlerRequired = true;
    }

    public String assemble(String body) {
        StringBuilder assembly = new StringBuilder();
        assembly.append("; Jaca -> x86-64 NASM (Linux syscalls)\n")
                .append("default rel\n")
                .append("global _start\n\n");
        if (inputErrorHandlerRequired) {
            assembly.append("section .rodata\n")
                    .append("jaca_msg_input_error: db \"Erro: entrada invalida; esperado inteiro signed de 64 bits.\", 10\n")
                    .append("jaca_msg_input_error_len equ $ - jaca_msg_input_error\n\n");
        }
        if (divisionErrorHandlerRequired) {
            if (!inputErrorHandlerRequired) {
                assembly.append("section .rodata\n");
            }
            assembly.append("jaca_msg_division_error: db \"Erro: divisao por zero.\", 10\n")
                    .append("jaca_msg_division_error_len equ $ - jaca_msg_division_error\n\n");
        }
        assembly.append("section .bss\n");
        for (String name : storage) {
            assembly.append(name).append(": resq 1\n");
        }
        if (printRoutineRequired) {
            assembly.append("jaca_output_buffer: resb 32\n");
        }
        if (readRoutineRequired) {
            assembly.append("jaca_input_byte: resb 1\n");
        }
        assembly.append("\nsection .text\n")
                .append("_start:\n")
                .append(body)
                .append("\tmov eax, 60\n")
                .append("\txor edi, edi\n")
                .append("\tsyscall\n");
        appendPrintRoutine(assembly);
        appendReadRoutine(assembly);
        appendErrorHandler(assembly, divisionErrorHandlerRequired, DIVISION_ERROR_LABEL,
                "jaca_msg_division_error", "jaca_msg_division_error_len");
        appendErrorHandler(assembly, inputErrorHandlerRequired, INPUT_ERROR_LABEL,
                "jaca_msg_input_error", "jaca_msg_input_error_len");
        assembly.append("\nsection .note.GNU-stack noalloc noexec nowrite progbits\n");
        return assembly.toString();
    }

    private String reserve(String name) {
        storage.add(name);
        return name;
    }

    private void appendPrintRoutine(StringBuilder assembly) {
        if (!printRoutineRequired) {
            return;
        }
        assembly.append("\njaca_print_int:\n")
                .append("\tlea rsi, [rel jaca_output_buffer + 31]\n")
                .append("\tmov byte [rsi], 10\n")
                .append("\txor r8d, r8d\n")
                .append("\ttest rax, rax\n")
                .append("\tjns .Ljaca_print_magnitude_ready\n")
                .append("\tmov r8d, 1\n")
                .append("\tneg rax\n")
                .append(".Ljaca_print_magnitude_ready:\n")
                .append("\tmov ebx, 10\n")
                .append(".Ljaca_print_digits:\n")
                .append("\txor edx, edx\n")
                .append("\tdiv rbx\n")
                .append("\tadd dl, '0'\n")
                .append("\tdec rsi\n")
                .append("\tmov [rsi], dl\n")
                .append("\ttest rax, rax\n")
                .append("\tjnz .Ljaca_print_digits\n")
                .append("\ttest r8d, r8d\n")
                .append("\tjz .Ljaca_print_write\n")
                .append("\tdec rsi\n")
                .append("\tmov byte [rsi], '-'\n")
                .append(".Ljaca_print_write:\n")
                .append("\tlea rdx, [rel jaca_output_buffer + 32]\n")
                .append("\tsub rdx, rsi\n")
                .append("\tmov eax, 1\n")
                .append("\tmov edi, 1\n")
                .append("\tsyscall\n")
                .append("\tret\n");
    }

    private void appendReadRoutine(StringBuilder assembly) {
        if (!readRoutineRequired) {
            return;
        }
        assembly.append("\njaca_read_int:\n")
                .append("\txor r8d, r8d\n")
                .append("\txor r9d, r9d\n")
                .append("\txor r10d, r10d\n")
                .append(".Ljaca_read_next:\n")
                .append("\txor eax, eax\n")
                .append("\txor edi, edi\n")
                .append("\tlea rsi, [rel jaca_input_byte]\n")
                .append("\tmov edx, 1\n")
                .append("\tsyscall\n")
                .append("\tcmp rax, 1\n")
                .append("\tje .Ljaca_read_byte\n")
                .append("\ttest rax, rax\n")
                .append("\tjs ").append(INPUT_ERROR_LABEL).append('\n')
                .append("\tjz .Ljaca_read_eof\n")
                .append("\tjmp ").append(INPUT_ERROR_LABEL).append('\n')
                .append(".Ljaca_read_byte:\n")
                .append("\tmovzx eax, byte [rel jaca_input_byte]\n")
                .append("\tcmp al, 10\n")
                .append("\tje .Ljaca_read_done\n")
                .append("\tcmp al, 13\n")
                .append("\tje .Ljaca_read_next\n")
                .append("\ttest r9d, r9d\n")
                .append("\tjnz .Ljaca_read_digit\n")
                .append("\ttest r8d, r8d\n")
                .append("\tjnz .Ljaca_read_digit\n")
                .append("\tcmp al, '-'\n")
                .append("\tje .Ljaca_read_negative_sign\n")
                .append("\tcmp al, '+'\n")
                .append("\tje .Ljaca_read_positive_sign\n")
                .append(".Ljaca_read_digit:\n")
                .append("\tcmp al, '0'\n")
                .append("\tjb ").append(INPUT_ERROR_LABEL).append('\n')
                .append("\tcmp al, '9'\n")
                .append("\tja ").append(INPUT_ERROR_LABEL).append('\n')
                .append("\tsub al, '0'\n")
                .append("\tmovzx eax, al\n")
                .append("\timul r10, r10, 10\n")
                .append("\tjo ").append(INPUT_ERROR_LABEL).append('\n')
                .append("\ttest r8d, r8d\n")
                .append("\tjnz .Ljaca_read_subtract_digit\n")
                .append("\tadd r10, rax\n")
                .append("\tjo ").append(INPUT_ERROR_LABEL).append('\n')
                .append("\tjmp .Ljaca_read_digit_done\n")
                .append(".Ljaca_read_subtract_digit:\n")
                .append("\tsub r10, rax\n")
                .append("\tjo ").append(INPUT_ERROR_LABEL).append('\n')
                .append(".Ljaca_read_digit_done:\n")
                .append("\tinc r9d\n")
                .append("\tjmp .Ljaca_read_next\n")
                .append(".Ljaca_read_negative_sign:\n")
                .append("\tmov r8d, 1\n")
                .append("\tjmp .Ljaca_read_next\n")
                .append(".Ljaca_read_positive_sign:\n")
                .append("\tmov r8d, 2\n")
                .append("\tjmp .Ljaca_read_next\n")
                .append(".Ljaca_read_eof:\n")
                .append("\ttest r9d, r9d\n")
                .append("\tjz ").append(INPUT_ERROR_LABEL).append('\n')
                .append(".Ljaca_read_done:\n")
                .append("\ttest r9d, r9d\n")
                .append("\tjz ").append(INPUT_ERROR_LABEL).append('\n')
                .append("\tmov rax, r10\n")
                .append("\tret\n");
    }

    private void appendErrorHandler(StringBuilder assembly, boolean required, String label,
            String message, String messageLength) {
        if (required) {
            assembly.append(label).append(":\n")
                    .append("\tmov eax, 1\n")
                    .append("\tmov edi, 2\n")
                    .append("\tlea rsi, [rel ").append(message).append("]\n")
                    .append("\tmov edx, ").append(messageLength).append('\n')
                    .append("\tsyscall\n")
                    .append("\tmov eax, 60\n")
                    .append("\tmov edi, 1\n")
                    .append("\tsyscall\n");
        }
    }
}
