package pt.up.fe.comp2026.analysis;

import pt.up.fe.comp.jmm.analysis.table.MethodSymbol;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.reflection.Importer;
import pt.up.fe.comp.jmm.analysis.table.type.JmmType;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

public class UndeclaredCall extends AnalysisVisitor {
    private Importer importer;

    @Override
    public void buildVisitor() {
        addVisit(JmmKind.FUNCTION_CALL, this::visitCalls);
        addVisit(JmmKind.NEW_OBJECT, this::visitInstantiations);
    }

    private Void visitCalls(JmmNode call, SymbolTable table) {
        this.importer = Importer.fromThisClassPath();

        List<JmmNode> children = call.getChildren();

        // Get type of call (this, new, or reference)
        JmmNode receiver = children.getFirst();

        // Get arguments and argument Types (to compare later)
        List<JmmNode> args = children.subList(1, children.size());
        List<JmmType> argTypes = args.stream().map(arg -> TypeUtils.with(table).getExprType(arg)).toList();

        if (JmmKind.THIS.check(receiver)) {
            String calledName = call.get("name");
            List<MethodSymbol> candidateMethods = table.getMethods(calledName);

            // Check if method exists in current class
            if (!candidateMethods.isEmpty()) {
                for (MethodSymbol method : candidateMethods) {
                    if (matches(method, argTypes)) {
                        return null;
                    }
                }
                addReport(newError(call, String.format("Method '%s' exists but argument types do not match.", calledName)));
            }
            // If not, try super class
            // .this methods cannot have imported methods, only inherited
            else if (table.getSuperFullyQualifiedName() != null) {
                String extName = table.getSuperFullyQualifiedName();

                // Try the local import first, implicit second
                Optional<SymbolTable> extTable = importer.getSymbolTableOf(extName)
                        .or(() -> importer.tryImplicitImport(extName));

                if (extTable.isPresent()) {
                    if (searchMethod(argTypes, calledName, extTable.get())) return null;
                }

                addReport(newError(call, String.format("Method '%s' does not exist.", calledName)));
            }
            else {
                addReport(newError(call, String.format("Method '%s' does not exist.", calledName)));
            }

        } else if (JmmKind.VAR_REF_EXPR.check(receiver)) {
            String calledName = call.get("name");

            for (String importedClass : table.getImports()) {
                Optional<SymbolTable> importedTable = importer.getSymbolTableOf(importedClass);

                if (importedTable.isPresent()) {
                    if (searchMethod(argTypes, calledName, importedTable.get())) return null;
                }
            }
            addReport(newError(call, String.format("Method '%s' does not exist.", calledName)));

        } else {
            addReport(newError(call, "Unsupported receiver type."));
        }

        return null;
    }

    private Void visitInstantiations(JmmNode call, SymbolTable table) {
        this.importer = Importer.fromThisClassPath();

        List<JmmNode> children = call.getChildren();
        String calledName = call.get("name");

        // Try self import
        if (Objects.equals(calledName, table.getClassName())) {
            if (children.size() > 1) {
                if (checkForConstructor(call, table, children, calledName)) return null;
            }
            else return null;
        }

        // Try Implicit Import
        else if (importer.isImplicitImport(calledName)) {
            Optional<SymbolTable> extTable = importer.tryImplicitImport(calledName);
            if (extTable.isPresent() && Objects.equals(extTable.get().getClassName(), calledName)) {
                if (children.size() > 1) {
                    if (checkForConstructor(call, table, children, calledName)) return null;
                } else return null;
            }
            addReport(newError(call, String.format("Implicit Class '%s' does not exist.", calledName)));
        }
        // Try imported classes
        else {
            List<String> imports = table.getImports();

            for (String imp : imports) {
                Optional<SymbolTable> impTable = importer.getSymbolTableOf(imp);
                if (impTable.isPresent()) {
                    if (Objects.equals(impTable.get().getClassName(), calledName)) {
                        if (children.size() > 1) {
                            if (checkForConstructor(call, table, children, calledName)) return null;
                        } else return null;
                    }
                }
            }
            addReport(newError(call, String.format("Imported Class '%s' does not exist.", calledName)));
        }

        return null;
    }

    private boolean checkForConstructor(JmmNode call, SymbolTable table, List<JmmNode> children, String calledName) {
        List<JmmNode> args = children.subList(1, children.size());
        List<JmmType> argTypes = args.stream().map(arg -> TypeUtils.with(table).getExprType(arg)).toList();

        if (!args.isEmpty()) {
            List<MethodSymbol> candidateMethods = table.getMethods(calledName);
            if (!candidateMethods.isEmpty()) {
                for (MethodSymbol method : candidateMethods) {
                    if (matches(method, argTypes)) {
                        return true;
                    }
                }
            }
        }
        addReport(newError(call, String.format("Method '%s' does not exist.", calledName)));
        return false;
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


