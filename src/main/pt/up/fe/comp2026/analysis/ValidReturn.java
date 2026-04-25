package pt.up.fe.comp2026.analysis;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmPrimitiveType;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

public class ValidReturn extends AnalysisVisitor {
    @Override
    public void buildVisitor() {
        addVisit(JmmKind.METHOD_DECL, this::visitMethod);
    }

    private Void visitMethod(JmmNode method, SymbolTable table) {
        var method_type = TypeUtils.convertType(method.getChildren(JmmKind.TYPE).getFirst());
        if (method.getChildren(JmmKind.RETURN_STMT).isEmpty()) {
            if (method_type != JmmPrimitiveType.VOID) {
                addReport(newError(method, String.format("Method %s is of type %s and is missing a return", method.get("name"), method_type)));
            }
            return null;
        }

        var return_stmt = method.getChildren(JmmKind.RETURN_STMT).getFirst();
        if (return_stmt.getChildren(JmmKind.EXPR).isEmpty()) {
            if (method_type != JmmPrimitiveType.VOID) {
                addReport(newError(method, String.format("Method is of type %s but return statement is empty", method_type)));
            }
        } else {
            var return_type = TypeUtils.with(table).getExprType(return_stmt.getChildren(JmmKind.EXPR).getFirst());
            if (!return_type.equals(method_type) && !return_type.print().endsWith(method_type.print())) {
                addReport(newError(method, String.format("Method type %s doesn't match return type %s", method_type, return_type)));
            }
        }

        return null;
    }
}
