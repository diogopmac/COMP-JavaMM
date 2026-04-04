package pt.up.fe.comp2026.analysis;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.reflection.Importer;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

public class AssignObjects extends AnalysisVisitor {

    @Override
    public void buildVisitor() {
        addVisit(JmmKind.ASSIGN_STMT, this::visitAssign);
    }

    private Void visitAssign(JmmNode assignStmt, SymbolTable table) {
        var rightExpr = assignStmt.getChildren().getLast();

        if (!JmmKind.NEW_OBJECT.check(rightExpr) && !JmmKind.VAR_REF_EXPR.check(rightExpr)) return null;

        var typeUtils = TypeUtils.with(table);
        var leftType = typeUtils.getVarType(assignStmt.get("var"), assignStmt);
        var rightType = typeUtils.getExprType(rightExpr);

        if (leftType.equals(rightType)) return null;
        if (!leftType.isClass() || !rightType.isClass()) return null;

        var leftClassName = leftType.asClass().name();
        var rightClassName = rightType.asClass().name();

        var importer = Importer.fromThisClassPath();

        var leftClass = importer.loadImplicit(leftClassName);
        var rightClass = importer.loadImplicit(rightClassName);

        if (leftClass.isEmpty() || rightClass.isEmpty()) return null;

        if (!leftClass.get().isAssignableFrom(rightClass.get())) {
            addReport(newError(assignStmt, String.format(
                    "Cannot assign '%s' to variable of type '%s'.",
                    rightClassName, leftClassName
            )));
        }

        return null;
    }
}