package pt.up.fe.comp2026.analysis;

import pt.up.fe.comp.jmm.analysis.table.MethodSymbol;
import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.reflection.Importer;
import pt.up.fe.comp.jmm.analysis.table.type.JmmType;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmArrayType;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmClassType;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmPrimitiveType;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

import java.util.List;
import java.util.Optional;

import static pt.up.fe.comp2026.analysis.UnavailableObject.matches;

public class UndeclaredCall extends AnalysisVisitor {
    private Importer importer;

    @Override
    public void buildVisitor() {
        addVisit(JmmKind.FUNCTION_CALL, this::visitCalls);
    }

    private Void visitCalls(JmmNode call, SymbolTable table) {
        this.importer = Importer.fromThisClassPath();

        List<JmmNode> children = call.getChildren();
        // The first child can be a PARENTHESIS_EXPR
        JmmNode firstChild = children.isEmpty() ? null : children.getFirst();
        JmmNode receiver = firstChild == null ? null : unwrapParenthesis(firstChild);

        boolean hasReceiver = receiver != null && isReceiver(receiver, table);

        String calledName = call.get("name");

        // Implicit call
        if (!hasReceiver) {
            List<JmmType> argTypes = children.stream()
                    .map(arg -> TypeUtils.with(table).getExprType(arg))
                    .toList();

            methodFinder(call, table, calledName, argTypes);
            return null;
        }

        // Get arguments and argument Types (to compare later)
        List<JmmNode> args = children.subList(1, children.size());
        List<JmmType> argTypes = args.stream().map(arg -> TypeUtils.with(table).getExprType(arg)).toList();

        if (JmmKind.THIS.check(receiver)) {
            methodFinder(call, table, calledName, argTypes);

        }
        else if (JmmKind.VAR_REF_EXPR.check(receiver)) {
            for (String importedClass : table.getImports()) {
                Optional<SymbolTable> importedTable = importer.getSymbolTableOf(importedClass);

                if (importedTable.isPresent()) {
                    if (searchMethod(argTypes, calledName, importedTable.get(), table)) return null;
                }
            }
            methodFinder(call, table, calledName, argTypes);
        }
        // For nested functions, recursively call visitCalls with the receiver
        else if (JmmKind.FUNCTION_CALL.check(receiver)) {
            visitCalls(receiver, table);
        }
        // NEW_OBJECT is not treated in this pass, but calls like
        // (new Object()).call() can happen, and these are valid
        else if (JmmKind.NEW_OBJECT.check(receiver)) {
            return null;
        }
        else {
            addReport(newError(call, "Unsupported receiver type."));
        }

        return null;
    }

    public static JmmNode unwrapParenthesis(JmmNode node) {
        while (JmmKind.PARENTHESIS_EXPR.check(node)) {
            node = node.getChild(0);
        }
        return node;
    }

    public static boolean isReceiver(JmmNode node, SymbolTable table) {
        // Both THIS and FUNCTION_CALL are receivers by default
        if (JmmKind.THIS.check(node)) return true;
        if (JmmKind.NEW_OBJECT.check(node)) return true;
        if (JmmKind.FUNCTION_CALL.check(node)) {
            try {
                JmmType returnType = TypeUtils.with(table).getExprType(node);
                return !(returnType instanceof JmmArrayType || returnType instanceof JmmPrimitiveType);
            } catch (RuntimeException e) {
                return true;
            }
        }

        // In case of VAR_REF_EXPR, it depends on the Type:
        // It can only be a receiver if it is a class, primitive are always arguments.
        // (hence the Try-Catch block. getExprType cannot return a class instantiation)
        if (JmmKind.VAR_REF_EXPR.check(node)) {
            try {
                JmmType type = TypeUtils.with(table).getExprType(node);
                return !(type instanceof JmmArrayType || type instanceof JmmPrimitiveType);
            } catch (RuntimeException e) {
                return true;
            }
        }

        return false;
    }

    private void methodFinder(JmmNode call, SymbolTable table, String calledName, List<JmmType> argTypes) {
        List<MethodSymbol> candidateMethods = table.getMethods(calledName);

        var args_mismatch = false;
        // Check if method exists in current class
        if (!candidateMethods.isEmpty()) {
            for (MethodSymbol method : candidateMethods) {
                if (matches(method, argTypes)) {
                    return;
                }
                if (searchClass(method.parameters().stream().map(Symbol::type).toList(), argTypes, table)) {
                    return;
                }
            }
            args_mismatch = true;
        }
        // If not, try super class
        // .this methods cannot have imported methods, only inherited
        if (table.getSuperFullyQualifiedName() != null) {
            String extName = table.getSuperFullyQualifiedName();

            // Try the local import first, implicit second
            Optional<SymbolTable> extTable = importer.getSymbolTableOf(extName)
                    .or(() -> importer.tryImplicitImport(extName));

            if (extTable.isPresent()) {
                if (searchMethod(argTypes, calledName, extTable.get(), table)) return;
            }

            addReport(newError(call, String.format("[1] Method '%s' does not exist.", calledName)));
            return;
        }
        if (args_mismatch) {
            addReport(newError(call, String.format("Method '%s' exists but argument types do not match.", calledName)));
        }
        else {
            addReport(newError(call, String.format("[2] Method '%s' does not exist.", calledName)));
        }

    }

    private boolean searchMethod(List<JmmType> argTypes, String calledName, SymbolTable importedTable, SymbolTable table) {
        List<MethodSymbol> importedMethods = importedTable.getMethods(calledName);

        if (!importedMethods.isEmpty()) {
            for (MethodSymbol method : importedMethods) {
                if (matches(method, argTypes)) {
                    return true;
                }
                if (searchClass(method.parameters().stream().map(Symbol::type).toList(), argTypes, table)) {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean searchClass(List<JmmType> parameters, List<JmmType> argTypes, SymbolTable table) {
        if (parameters.size() != argTypes.size()) return false;

        for (int i = 0; i < argTypes.size(); i++) {
            var expected = parameters.get(i);
            var actual = argTypes.get(i);

            if (expected.equals(actual)) continue;

            if (!(expected instanceof JmmClassType expectedClass && actual instanceof JmmClassType)) return false;

            String expectedName = expectedClass.fullyQualifiedName();
            String actualName = ((JmmClassType) actual).fullyQualifiedName();

            String expectedSimple = expectedName.contains(".") ? expectedName.substring(expectedName.lastIndexOf('.') + 1) : expectedName;
            String actualSimple = actualName.contains(".") ? actualName.substring(actualName.lastIndexOf('.') + 1) : actualName;
            if (expectedSimple.equals(actualSimple)) continue;

            if ("Object".equals(expectedName) || expectedName.endsWith(".Object")) return true;

            String search = actualName;
            boolean found = false;

            while (search != null) {
                if (search.equals(expectedName)) {
                    found = true;
                    break;
                }

                if (search.equals(table.getFullyQualifiedName())) {
                    search = table.getSuperFullyQualifiedName();

                } else {
                    String finalCur = search;

                    var curTable = importer.getSymbolTableOf(search)
                            .or(() -> importer.tryImplicitImport(finalCur));

                    if (curTable.isEmpty()) break;
                    search = curTable.get().getSuperFullyQualifiedName();
                }
            }

            if (!found) return false;
        }

        return true;
    }
}


