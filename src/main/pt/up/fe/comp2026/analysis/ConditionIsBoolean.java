package pt.up.fe.comp2026.analysis;

import pt.up.fe.comp.jmm.analysis.table.SymbolTable;
import pt.up.fe.comp.jmm.analysis.table.type.impls.JmmPrimitiveType;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp2026.ast.TypeUtils;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

public class ConditionIsBoolean extends AnalysisVisitor {

    @Override
    public void buildVisitor() {
        addVisit(JmmKind.IF_STMT,       this::visitCondition);
        addVisit(JmmKind.WHILE_STMT,    this::visitCondition);
        addVisit(JmmKind.DO_WHILE_STMT, this::visitCondition);
        addVisit(JmmKind.FOR_STMT,      this::visitForCondition);
    }

    private Void visitCondition(JmmNode condNode, SymbolTable table) {
        JmmNode condExpr;

        if (JmmKind.IF_STMT.check(condNode)) {
            JmmNode ifExpr = condNode.getChild(0);
            condExpr = ifExpr.getChild(0);

        } else if (JmmKind.DO_WHILE_STMT.check(condNode)) {
            var children = condNode.getChildren();
            condExpr = children.get(children.size() - 1);

        } else { // WHILE_STMT
            condExpr = condNode.getChild(0);
        }

        var type = TypeUtils.with(table).getExprType(condExpr);

        if (!type.equals(JmmPrimitiveType.BOOLEAN)) {

            String kind;
            if (JmmKind.IF_STMT.check(condNode)) kind = "if";
            else if (JmmKind.WHILE_STMT.check(condNode)) kind = "while";
            else kind = "do-while";

            var message = String.format(
                    "Condition of '%s' must be boolean, but found '%s'.",
                    kind, type.toString());
            addReport(newError(condExpr, message));
        }

        return null;
    }

    private Void visitForCondition(JmmNode forNode, SymbolTable table) {
        var typeUtils = TypeUtils.with(table);
        var children = forNode.getChildren();
        var exprChildren = children.subList(0, children.size() - 1);

        boolean hasInit = forNode.hasAttribute("var");
        int condIndex = hasInit ? 1 : 0;

        if (hasInit && !exprChildren.isEmpty()) {
            try {
                var leftType = typeUtils.getVarType(forNode.get("var"), forNode);
                var rightType = typeUtils.getExprType(exprChildren.get(0));
                if (!leftType.equals(rightType)) {
                    addReport(newError(forNode, String.format(
                            "Cannot assign '%s' to variable of type '%s'.",
                            rightType.toString(), leftType.toString()
                    )));
                    return null;
                }
            } catch (Exception e) {}
        }

        if (condIndex < exprChildren.size()) {
            try {
                var condExpr = exprChildren.get(condIndex);
                var type = typeUtils.getExprType(condExpr);
                if (!type.equals(JmmPrimitiveType.BOOLEAN)) {
                    addReport(newError(condExpr, String.format(
                            "Condition of 'for' must be boolean, but found '%s'.",
                            type.toString()
                    )));
                }
            } catch (Exception e) {}
        }

        return null;
    }
}
