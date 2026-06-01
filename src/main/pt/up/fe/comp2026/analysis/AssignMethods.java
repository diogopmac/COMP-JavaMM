package pt.up.fe.comp2026.analysis;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

public class AssignMethods extends AnalysisVisitor {

    @Override
    public void buildVisitor() {
        addVisit(JmmKind.ASSIGN_STMT, this::visitAssign);
    }

    private Void visitAssign(JmmNode assignStmt, SymbolTable table) {
        var rightExpr = assignStmt.getChildren().getLast();

        if (!JmmKind.FUNCTION_CALL.check(rightExpr)) return null;

        String methodName = rightExpr.get("name");
        if (table.getMethods(methodName).isEmpty()) return null;

        var typeUtils = TypeUtils.with(table);
        var leftType = typeUtils.getVarType(assignStmt.get("var"), assignStmt);

        if (assignStmt.getChildren().size() > 1) {

            int dimensionsAccessed =
                    assignStmt.getChildren().size() - 1;

            for (int i = 0; i < dimensionsAccessed; i++) {

                if (!leftType.isArray()) {
                    break;
                }

                leftType = leftType.asArray().itemType();
            }
        }

        var rightType = typeUtils.getExprType(rightExpr);

        if (!leftType.equals(rightType)) {
            addReport(newError(assignStmt, String.format(
                    "Cannot assign method return type '%s' to variable of type '%s'.",
                    rightType, leftType
            )));
        }

        return null;
    }
}
