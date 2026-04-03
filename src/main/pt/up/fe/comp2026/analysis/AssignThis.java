package pt.up.fe.comp2026.analysis;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

public class AssignThis extends AnalysisVisitor {

    @Override
    public void buildVisitor() {
        addVisit(JmmKind.ASSIGN_STMT, this::visitAssign);
    }

    private Void visitAssign(JmmNode assignStmt, SymbolTable table) {
        var rightExpr = assignStmt.getChildren().getLast();

        if (!JmmKind.THIS.check(rightExpr)) return null;

        var typeUtils = TypeUtils.with(table);
        var leftType = typeUtils.getVarType(assignStmt.get("var"), assignStmt);
        var thisType = typeUtils.getExprType(rightExpr);

        var parentClass = table.getSuper();

        if (!leftType.equals(thisType) && !leftType.asClass().name().equals(parentClass)) {
            addReport(newError(assignStmt, String.format(
                    "Cannot assign 'this' (type '%s') to variable of type '%s'.",
                    thisType, leftType
            )));
        }

        return null;
    }
}