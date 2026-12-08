package parser;

import java.io.StringReader;
import parser.ast.ASTNode;
import parser.ast.AssemblyCompiler;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;

final class AssemblyCompilerTest {
    @Test
    void emitsStandaloneNasmProgramWithSyscallIo() throws Exception {
        String assembly = compile("read(valor); print(valor + 2);");

        assertTrue(assembly.contains("global _start"));
        assertTrue(assembly.contains("default rel"));
        assertTrue(assembly.contains("section .bss"));
        assertTrue(assembly.contains("V0: resq 1"));
        assertTrue(assembly.contains("call jaca_read_int"));
        assertTrue(assembly.contains("call jaca_print_int"));
        assertTrue(assembly.contains("jaca_output_buffer: resb 32"));
        assertTrue(assembly.contains("\tmov eax, 1\n\tmov edi, 1\n\tsyscall\n"));
        assertFalse(assembly.contains("extern printf"));
        assertFalse(assembly.contains("extern scanf"));
    }

    @Test
    void emitsNativeArithmeticAndSignedComparisons() throws Exception {
        String assembly = compile("print(1 + 2); print(4 - 3); print(3 * 2); "
                + "print(7 / 2); print(7 % 2); print(1 < 2); print(2 <= 2); "
                + "print(3 > 2); print(3 >= 3); print(2 == 2); print(2 != 3);");

        assertTrue(assembly.contains("add rax, [rel T"));
        assertTrue(assembly.contains("sub rax, rcx"));
        assertTrue(assembly.contains("imul rax, [rel T"));
        assertTrue(assembly.contains("idiv qword [rel T"));
        assertTrue(assembly.contains("setl al"));
        assertTrue(assembly.contains("setle al"));
        assertTrue(assembly.contains("setg al"));
        assertTrue(assembly.contains("setge al"));
        assertTrue(assembly.contains("sete al"));
        assertTrue(assembly.contains("setne al"));
        assertTrue(assembly.contains("movzx rax, al"));
    }

    @Test
    void emitsControlFlowAndHandlesEmptyBranches() throws Exception {
        String assembly = compile("if (1 < 2) then {} else { print(0); } "
                + "while (1 > 2) {}");

        assertTrue(assembly.contains("test rax, rax"));
        assertTrue(assembly.contains("jz .Ljaca_"));
        assertTrue(assembly.contains("jmp .Ljaca_"));
        assertTrue(assembly.contains("section .text\n_start:"));
    }

    @Test
    void divisionAndInputHaveExplicitRuntimeErrorHandlers() throws Exception {
        String assembly = compile("read(x); print(1 / x);");

        assertTrue(assembly.contains("jz " + parser.ast.compiler.AssemblyContext.DIVISION_ERROR_LABEL));
        assertTrue(assembly.contains(parser.ast.compiler.AssemblyContext.DIVISION_ERROR_LABEL + ":"));
        assertTrue(assembly.contains(parser.ast.compiler.AssemblyContext.INPUT_ERROR_LABEL + ":"));
        assertTrue(assembly.contains("Erro: divisao por zero."));
        assertTrue(assembly.contains("Erro: entrada invalida"));
    }

    @Test
    void preservesIntegerPrecisionAndSupportsSigned64BitBoundaries() throws Exception {
        String assembly = compile("print(3.9); print(-3.9); print(9223372036854775807); "
                + "print(-9223372036854775808);");

        assertTrue(assembly.contains("mov rax, 3 ; literal"));
        assertTrue(assembly.contains("\tneg rax\n"));
        assertTrue(assembly.contains("mov rax, 9223372036854775807 ; literal"));
        assertTrue(assembly.contains("mov rax, -9223372036854775808 ; minimo signed de 64 bits"));
    }

    @Test
    void rejectsLiteralsOutsideSigned64BitRangeAndNonFiniteValues() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> compile("print(9223372036854775808);"));
        assertThrows(IllegalArgumentException.class, () -> compile("print(1e309);"));
    }

    @Test
    void compilerCanBeReusedWithoutStaleDataOrErrorHandlers() throws Exception {
        AssemblyCompiler compiler = new AssemblyCompiler();
        String first = compiler.compile(parse("x = 2; print(10 / x);"));
        String second = compiler.compile(parse("print(7);"));

        assertTrue(first.contains("jaca_msg_division_error"));
        assertTrue(second.contains("mov rax, 7 ; literal"));
        assertFalse(second.contains("V0: resq 1"));
        assertFalse(second.contains("T0: resq 1"));
        assertFalse(second.contains("jaca_division_error:"));
    }

    @Test
    void syntaxErrorsAreNotAcceptedAsPartialPrograms() {
        assertThrows(Exception.class, () -> parse("x = ;"));
    }

    private static String compile(String source) throws Exception {
        return new AssemblyCompiler().compile(parse(source));
    }

    private static ASTNode parse(String source) throws Exception {
        Scanner scanner = new Scanner(new StringReader(source));
        Parser parser = new Parser(scanner);
        parser.parse();
        if (parser.getSyntaxErrorCount() > 0) {
            throw new IllegalArgumentException("Erro de sintaxe no programa de teste.");
        }
        ASTNode root = parser.getAST();
        if (root == null) {
            throw new IllegalStateException("Parser nao produziu AST para o teste.");
        }
        return root;
    }
}
