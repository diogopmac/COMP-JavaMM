package pt.up.fe.comp2026.analysis;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

public class AssignmentMethod extends AnalysisVisitor {

    @Override
    public void buildVisitor() {
        addVisit(JmmKind.METHOD_DECL, this::visitMethod);
    }


    private Void visitMethod(JmmNode method, SymbolTable table) {
        var signature = TypeUtils.with(table).getMethodDeclSignature(method);
        var methodSymbol = table.getMethod(signature).orElse(null);
        if (methodSymbol == null) return null;

        method.getDescendants(JmmKind.ASSIGN_STMT).forEach(assignStmt -> {
            var rightExpr = assignStmt.getChildren().getLast();
            if (!JmmKind.FUNCTION_CALL.check(rightExpr)) return;

            String methodName = rightExpr.get("name");
            if (table.getMethods(methodName).isEmpty()) return;

            String varName = assignStmt.get("var");
            var leftVarType = TypeUtils.with(table).getVarType(varName, assignStmt);
            var rightExprType = TypeUtils.with(table).getExprType(rightExpr);

            if (!leftVarType.equals(rightExprType)) {
                var message = String.format("Cannot assign method return type '%s' to variable of type '%s'.", rightExprType, leftVarType);
                addReport(newError(assignStmt, message));
            }
        });

        return null;
    }
}
