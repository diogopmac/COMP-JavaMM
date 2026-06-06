package pt.up.fe.comp2026.optimization;

import pt.up.fe.comp.jmm.ast.AJmmVisitor;
import pt.up.fe.comp.jmm.ast.JmmNode;
import pt.up.fe.comp.jmm.ast.JmmNodeImpl;
import pt.up.fe.comp2026.jmm.ast.JmmKind;

import java.util.*;

public class ConstantPropagationVisitor extends AJmmVisitor<Void, JmmNode> {
    private final Map<String, JmmNode> constants = new HashMap<>();
    boolean changed = false;

    @Override
    protected void buildVisitor(){
        addVisit(JmmKind.ASSIGN_STMT, this::visitAssignStmt);
        addVisit(JmmKind.VAR_REF_EXPR, this::visitVarRef);
        addVisit(JmmKind.IF_STMT, this::visitIf);
        setDefaultVisit(this::visitDefault);
    }

    private JmmNode visitDefault(JmmNode node, Void unused) {
        for (int i = 0; i < node.getNumChildren(); i++) {
            var child = visit(node.getChild(i));
            node.setChild(child, i);
        }
        return node;
    }

    private JmmNode visitAssignStmt(JmmNode node, Void unused) {
        List<JmmNode> children = node.getChildren();

        if (children.size() == 1) {
            var rhs = visit(node.getChild(0));
            if (rhs != null) {
                if (JmmKind.INTEGER_LITERAL.check(rhs)) {
                    constants.put(node.get("var"), rhs);
                }
                node.setChild(rhs, 0);
            }
        }

        return node;
    }

    private JmmNode visitVarRef(JmmNode node, Void unused) {
        String name = node.get("name");

        if (constants.containsKey(name)) {
            var literalNode = constants.get(name);
            var cloned = literalNode.copy(JmmKind.INTEGER_LITERAL);
            changed = true;
            return cloned;
        }

        return node;
    }

    private JmmNode visitIf(JmmNode node, Void unused) {
        JmmNode ifExpr = node.getChild(0);
        JmmNode elseExpr = node.getChild(1);

        var condition = visit(ifExpr.getChild(0));
        ifExpr.setChild(condition, 0);

        var then = visit(ifExpr.getChild(1));
        ifExpr.setChild(then, 1);

        var updatedElse = visit(elseExpr.getChild(0));
        elseExpr.setChild(updatedElse, 0);

        assignedVars(ifExpr.getChild(1)).forEach(constants::remove);
        assignedVars(elseExpr.getChild(0)).forEach(constants::remove);

        return node;
    }

    private Set<String> assignedVars(JmmNode node) {
        Set<String> vars = new HashSet<>();

        if (JmmKind.ASSIGN_STMT.check(node)) {
            vars.add(node.get("var"));
        }

        for (var child : node.getChildren()) {
            vars.addAll(assignedVars(child));
        }

        return vars;
    }

}
