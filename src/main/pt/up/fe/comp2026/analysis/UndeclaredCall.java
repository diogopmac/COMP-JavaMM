package pt.up.fe.comp2026.analysis;

import pt.up.fe.comp.jmm.analysis.table.MethodSymbol;
import pt.up.fe.comp.jmm.analysis.table.Symbol;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.reflection.Importer;
import pt.up.fe.comp.jmm.analysis.table.type.JmmType;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class UndeclaredCall extends AnalysisVisitor {
    private Importer importer;

    @Override
    public void buildVisitor() {
        addVisit(JmmKind.FUNCTION_CALL, this::visitCalls);
    }

    private Void visitCalls(JmmNode call, SymbolTable table) {
        this.importer = Importer.fromThisClassPath();

        List<JmmNode> children = call.getChildren();

        // No argument implicit call
        if (children.isEmpty()) {
            String calledName = call.get("name");
            List<MethodSymbol> candidateMethods = table.getMethods(calledName);

            if (!candidateMethods.isEmpty()) {
                for (MethodSymbol method : candidateMethods) {
                    if (Objects.equals(method.name(), calledName)) return null;
                }
                addReport(newError(call, String.format("Method '%s' exists but argument types do not match.", calledName)));
            }
        }

        // Get type of call (this, new, or reference)
        JmmNode receiver = children.getFirst();

        // Get arguments and argument Types (to compare later)
        List<JmmNode> args = children.subList(1, children.size());
        List<JmmType> argTypes = args.stream().map(arg -> TypeUtils.with(table).getExprType(arg)).toList();

        if (JmmKind.THIS.check(receiver)) {
            String calledName = call.get("name");

            methodFinder(call, table, calledName, argTypes);

        } else if (JmmKind.VAR_REF_EXPR.check(receiver)) {
            String calledName = call.get("name");

            for (String importedClass : table.getImports()) {
                Optional<SymbolTable> importedTable = importer.getSymbolTableOf(importedClass);

                if (importedTable.isPresent()) {
                    if (searchMethod(argTypes, calledName, importedTable.get())) return null;
                }
            }

            methodFinder(call, table, calledName, argTypes);

        }
        // For nested functions, recursively call visitCalls with the receiver
        else if (JmmKind.FUNCTION_CALL.check(receiver)) {
            visitCalls(receiver, table);
        }
        // Implicit call WITH arguments
        else if (!argTypes.isEmpty()) {
            String calledName = call.get("name");
            List<JmmType> implicitTypes = children.stream().map(arg -> TypeUtils.with(table).getExprType(arg)).toList();

            List<MethodSymbol> candidateMethods = table.getMethods(calledName);

            if (!candidateMethods.isEmpty()) {
                for (MethodSymbol method : candidateMethods) {
                    if (matches(method, implicitTypes)) {
                        return null;
                    }
                }
                addReport(newError(call, String.format("Method '%s' exists but argument types do not match.", calledName)));
            }
        }
        else {
            addReport(newError(call, "Unsupported receiver type."));
        }

        return null;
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
                if (searchMethod(argTypes, calledName, extTable.get())) return;
            }

            addReport(newError(call, String.format("Method '%s' does not exist.", calledName)));
        }
        if (args_mismatch) {
            addReport(newError(call, String.format("Method '%s' exists but argument types do not match.", calledName)));
        }
        else {
            addReport(newError(call, String.format("Method '%s' does not exist.", calledName)));
        }

    }

    private boolean searchMethod(List<JmmType> argTypes, String calledName, SymbolTable importedTable) {
        List<MethodSymbol> importedMethods = importedTable.getMethods(calledName);

        if (!importedMethods.isEmpty()) {
            for (MethodSymbol method : importedMethods) {
                if (matches(method, argTypes)) {
                    return true;
                }
            }
        }

        return false;
    }

    private boolean matches(MethodSymbol m, List<JmmType> argTypes) {
        if (m.parameters().size() != argTypes.size()) {
            return false;
        }
        for (int i = 0; i < argTypes.size(); i++) {
            if (!m.parameters().get(i).type().equals(argTypes.get(i))) {
                return false;
            }
        }
        return true;
    }
}


