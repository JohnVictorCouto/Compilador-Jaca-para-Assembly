# Compilador Jaca para Assembly x86-64

O projeto implementa uma linguagem didática chamada Jaca. Ela pode ser interpretada na JVM ou compilada para NASM x86-64 como um executável Linux autônomo, pronto para o simulador [x86-64 playground](https://app.x64.halb.it/).

## Visão geral

```mermaid
flowchart LR
    A["Arquivo .jaca"] --> B["Scanner JFlex"]
    B --> C["Parser Java CUP"]
    C --> D["Árvore AST"]
    D --> E["AssemblyCompiler<br/>Visitor&lt;String&gt;"]
    E --> F["Assembly NASM x86-64"]
    F --> G["x86-64 playground"]
    D --> I["Interpreter<br/>Visitor&lt;Value&gt;"]
    I --> J["Execução na JVM"]
```

O scanner e o parser reconhecem a linguagem e constroem a AST. O interpretador e o compilador percorrem os mesmos nós; a gramática não depende do backend.

## Requisitos

- JDK 17 ou superior.
- Maven 3.8 ou superior.
- Para testar o Assembly online: navegador e acesso ao [x86-64 playground](https://app.x64.halb.it/).
- Para montar e executar localmente, opcionalmente: NASM e `ld` em Linux/WSL.

No Windows, o simulador funciona no navegador; não é necessário instalar NASM, GCC ou WSL para testar o código.

Para montagem local opcional, instale NASM e binutils em Linux/WSL:

```bash
sudo apt update
sudo apt install nasm binutils
```

O Maven gera o scanner e o parser a partir das especificações em `src/main/jflex/scanner.jflex` e `src/main/cup/parser.cup`. Não edite arquivos gerados em `target/`.

## Compilar e testar o projeto Java

Execute na raiz do projeto:

```bash
mvn clean test
mvn clean package
```

O JAR executável será criado em:

```text
target/jacacc-1.0-jar-with-dependencies.jar
```

## Usar o compilador

### Interpretar um programa Jaca

```bash
java -jar target/jacacc-1.0-jar-with-dependencies.jar --interpret examples/fatorial.jaca
```

A forma histórica também continua disponível:

```bash
java -jar target/jacacc-1.0-jar-with-dependencies.jar examples/fatorial.jaca
```

### Gerar Assembly NASM para o simulador

Imprima o Assembly no terminal:

```bash
java -jar target/jacacc-1.0-jar-with-dependencies.jar --compile examples/fatorial.jaca
```

Grave-o em um arquivo `.asm`:

```bash
java -jar target/jacacc-1.0-jar-with-dependencies.jar --compile examples/fatorial.jaca -o examples/fatorial.asm
```

A confirmação de gravação é enviada para `stderr`; o Assembly vai para `stdout` quando `-o` não é usado. O arquivo gerado é um executável Linux autônomo: não depende de `printf`, `scanf`, GCC ou de bibliotecas C.

### Executar no x86-64 playground

1. Gere o Assembly, por exemplo com o comando acima e `-o examples/fatorial.asm`.
2. Abra o [x86-64 playground](https://app.x64.halb.it/).
3. No seletor **Assembler**, escolha **Nasm**. O código gerado usa sintaxe NASM.
4. Abra `examples/fatorial.asm` em um editor, copie o arquivo completo e cole no editor do simulador.
5. Clique em **compile**. Depois que o ELF for montado e ligado, use **starti**, **run**, **stepi** ou **continue** para executar ou depurar.

O programa escreve na saída padrão usando syscalls Linux (`write`) e termina com `exit`; não requer runtime C nem etapa manual de linkedição no simulador. O simulador roda o código em um ambiente x86-64 Linux emulado no navegador.

### Montar, ligar e executar no Linux/WSL

O mesmo arquivo também pode ser montado e ligado localmente sem GCC:

```bash
nasm -f elf64 examples/fatorial.asm -o examples/fatorial.o
ld examples/fatorial.o -o examples/fatorial
./examples/fatorial
```

O programa de exemplo `examples/entrada.jaca` lê um inteiro decimal de uma linha da entrada padrão e o imprime. A leitura compilada aceita um sinal `+` ou `-` opcional, sem espaços, e rejeita entradas inválidas ou fora da faixa signed de 64 bits.

### Ajuda e REPL

```bash
java -jar target/jacacc-1.0-jar-with-dependencies.jar --help
java -jar target/jacacc-1.0-jar-with-dependencies.jar
```

Sem argumentos, inicia o REPL: digite um bloco e finalize-o com uma linha vazia; `exit` encerra a sessão.

## Linguagem Jaca implementada

| Construção | Exemplo |
| --- | --- |
| Atribuição | `total = 12;` |
| Impressão | `print(total + 1);` |
| Leitura numérica | `read(total);` |
| Bloco | `{ total = total + 1; print(total); }` |
| Comando vazio | `;` |
| Condicional sem `else` | `if (total > 0) then { print(total); }` |
| Condicional com `else` | `if (total == 0) then { print(0); } else { print(1); }` |
| Repetição | `while (total < 10) { total = total + 1; }` |

Operadores de expressão: menos unário (`-`), multiplicação (`*`), divisão (`/`), resto (`%`), adição (`+`), subtração (`-`), igualdade (`==`, `!=`) e comparação (`<`, `>`, `<=`, `>=`). A precedência é: menos unário; operadores multiplicativos; operadores aditivos; comparadores e igualdade. Operadores binários associam à esquerda e parênteses alteram a ordem de avaliação.

Comentários Jaca começam com `#` e vão até o fim da linha.

## Backend x86-64 NASM para Linux

O compilador emite um programa Linux executável com o ponto de entrada `_start`. A entrada e a saída são implementadas com syscalls Linux, sem funções externas:

- Valores numéricos e temporários usam registradores e palavras signed de 64 bits.
- Variáveis e valores intermediários são reservados na seção `.bss`.
- `print` converte o inteiro para decimal e escreve o resultado e uma quebra de linha com `write`.
- `read` lê uma linha de `stdin` com `read`, analisa o inteiro decimal e rejeita erro de formato ou overflow com uma mensagem e código de saída diferente de zero.
- Operações `+`, `-` e `*` usam instruções nativas (`add`, `sub`, `imul`); divisão e resto usam `idiv`.
- Comparações usam `cmp` e instruções `setcc`, produzindo `0` ou `1`.
- Divisão por zero é detectada antes de executar `idiv`; o programa escreve uma mensagem de erro em `stderr` e retorna código `1`.
- O caso `-9223372036854775808 / -1`, que não pode ser executado por `idiv`, é tratado explicitamente com aritmética signed de 64 bits.
- Labels de controle são internos e únicos. `if`, `else` e `while` viram saltos condicionais e incondicionais.
- Literais decimais são truncados em direção a zero. Valores não finitos ou fora do intervalo signed de 64 bits são rejeitados na compilação.

Os comandos `if` e `while` tratam zero como falso e qualquer valor não zero como verdadeiro no backend. O interpretador Jaca exige booleanos para as condições; use comparações para manter a mesma semântica nos dois modos.

## Interpretador e backend: diferenças

- O interpretador usa `Double` e também aceita valores booleanos em algumas operações; o Assembly compilado usa inteiros signed de 64 bits.
- A entrada compilada é numérica. O interpretador também aceita `true` e `false` em `read`.
- A aritmética de registradores de 64 bits tem comportamento de complemento de dois para soma, subtração e multiplicação. O interpretador usa ponto flutuante e pode produzir resultados diferentes.
- Divisão e resto no backend são operações inteiras, com quociente truncado em direção a zero e resto com o sinal do dividendo.
- Variáveis não atribuídas começam em zero na área `.bss`; o interpretador detecta leitura antes de atribuição.
- O backend é direcionado a x86-64 Linux, incluindo o ambiente Linux emulado pelo playground; não é diretamente compatível com Windows nativo, ARM ou outros formatos de Assembly.

## Exemplos

Os arquivos `.jaca` em `examples/` cobrem atribuições, entrada e saída, comparações, laços, negativos, fatorial e divisão/resto.

### Aritmética e precedência

```jaca
print(1 + 2 * 3);
print((1 + 2) * 3);
```

Resultados: `7` e `9`.

### Negativos, divisão e resto

```jaca
print(-3 * 4);
print(-17 / 5);
print(-17 % 5);
```

Resultados: `-12`, `-3` e `-2`.

### Entrada

```jaca
read(valor);
print(valor);
```

Digite um inteiro decimal quando o executável solicitar a entrada.

### Contagem e fatorial

```jaca
i = 1;
while (i <= 10) {
    print(i);
    i = i + 1;
}

n = 5;
f = 1;
while (n > 1) {
    f = f * n;
    n = n - 1;
}
print(f);
```

A primeira repetição imprime `1` a `10`; o fatorial de `5` imprime `120`.

## Estrutura do projeto

| Arquivo/pasta | Responsabilidade |
| --- | --- |
| `src/main/jflex/scanner.jflex` | Tokens, identificadores, literais e comentários. |
| `src/main/cup/parser.cup` | Gramática Jaca e construção da AST. |
| `src/main/java/parser/Main.java` | CLI, leitura de arquivos, compilação, interpretação e REPL. |
| `src/main/java/parser/ast/ASTVisitor.java` | Contrato dos visitors da AST. |
| `src/main/java/parser/ast/Interpreter.java` | Execução da AST na JVM. |
| `src/main/java/parser/ast/AssemblyCompiler.java` | Tradução da AST para x86-64 NASM. |
| `src/main/java/parser/ast/compiler/AssemblyContext.java` | Variáveis, temporários, labels e estrutura do programa NASM. |
| `src/test/java/parser/AssemblyCompilerTest.java` | Testes de geração, operadores, controle de fluxo e limites. |
| `examples/` | Fontes Jaca de demonstração. |

## Diagnóstico rápido

| Sintoma | Verificação |
| --- | --- |
| Erro de sintaxe ao compilar no simulador | Selecione **Nasm** e cole o arquivo `.asm` completo, incluindo as seções e labels. |
| `nasm: command not found` na montagem local | Instale NASM na distribuição Linux/WSL; para testar no playground, a instalação local não é necessária. |
| Erro de linking local | Use `ld examples/fatorial.o -o examples/fatorial`; o objeto contém seu próprio ponto de entrada `_start` e não usa libc. |
| `Erro: divisao por zero.` | O programa tentou dividir ou obter resto usando divisor zero. |
| `Erro: entrada invalida` | `read` esperava um inteiro decimal. |
| Saída diferente do interpretador | Confira tipos numéricos/booleanos, decimais truncados e a diferença entre inteiros de 64 bits e `Double`. |
