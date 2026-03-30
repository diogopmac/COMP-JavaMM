package pt.up.fe.comp2026.analysis;

import pt.up.fe.comp.jmm.analysis.table.MethodSymbol;
import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.reflection.Importer;
import pt.up.fe.comp.jmm.analysis.table.type.JmmType;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

import java.util.List;
import java.util.Optional;

public class UndeclaredCall extends AnalysisVisitor {
    private MethodSymbol currentMethod;
    private Importer importer;

    @Override
    public void buildVisitor() {
        addVisit(JmmKind.METHOD_DECL, this::visitMethodDecl);
        addVisit(JmmKind.FUNCTION_CALL, this::visitCalls);
    }

    private Void visitMethodDecl(JmmNode method, SymbolTable table) {
        var signature = TypeUtils.with(table).getMethodDeclSignature(method);
        currentMethod = table.getMethod(signature).orElseThrow();
        return null;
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
                    List<MethodSymbol> extMethods = extTable.get().getMethods(calledName);
                    if (!extMethods.isEmpty()) {
                        for (MethodSymbol method : extMethods) {
                            if (matches(method, argTypes)) {
                                return null;
                            }
                        }
                    }
                }
                addReport(newError(call, String.format("Method '%s' does not exist.", calledName)));
            }
            else {
                addReport(newError(call, String.format("Method '%s' does not exist.", calledName)));
            }

        } else if (JmmKind.VAR_REF_EXPR.check(receiver)) {
            // TODO

        } else if (JmmKind.NEW_OBJECT.check(receiver)) {
            // TODO

        } else {
            addReport(newError(call, "Unsupported receiver type."));
        }

        return null;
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


