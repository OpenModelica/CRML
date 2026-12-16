within CRML.ETL.Requirements;
block CheckAnytime
      protected
        parameter Integer N = CRML.ETL.Types.nMaxOverlap;
      public
        Connectors.Boolean4Input u "Boolean4 condition" annotation(
          Placement(transformation(extent = {{-120, -10}, {-100, 10}}), iconTransformation(extent = {{-120, -10}, {-100, 10}})));
        Connectors.TimeLocatorInput[N] tl annotation(
          Placement(transformation(extent = {{-10, 90}, {10, 110}}), iconTransformation(extent = {{-10, 90}, {10, 110}})));
        Connectors.Boolean4Output y "Result of the comparison" annotation(
          Placement(transformation(extent = {{100, -10}, {120, 10}})));
        CRML.Blocks.Logical4.And4_n and4(N = N) annotation(
          Placement(transformation(extent = {{70, -10}, {90, 10}})));
        Evaluator.Eval[N] eval annotation(
          Placement(transformation(extent = {{30, -10}, {50, 10}})));
        CRML.Blocks.Routing.Boolean4Replicator boolean4Replicator(nout = N) annotation(
          Placement(transformation(extent = {{-90, -10}, {-70, 10}})));
        CRML.Blocks.Logical4.bOr4
                                [N] or4_1 annotation(
          Placement(transformation(extent = {{-10, 10}, {10, 30}})));
        CRML.Blocks.Logical4.bNot4
                                 [N] not4_1 annotation(
          Placement(transformation(extent = {{-50, 20}, {-30, 40}})));
equation
        connect(tl, eval.tl) annotation(
          Line(points = {{0, 100}, {0, 60}, {40, 60}, {40, 10}}, color = {0, 0, 255}));
        connect(u, boolean4Replicator.u) annotation(
          Line(points = {{-110, 0}, {-92, 0}}, color = {162, 29, 33}));
        connect(eval.y, and4.u) annotation(
          Line(points = {{51, 0}, {69, 0}}, color = {162, 29, 33}));
        connect(and4.y, y) annotation(
          Line(points = {{91, 0}, {110, 0}}, color = {162, 29, 33}));
        connect(boolean4Replicator.y, eval.u) annotation(
          Line(points = {{-69, 0}, {29, 0}}, color = {162, 29, 33}));
        connect(not4_1.y, or4_1.u1) annotation(
          Line(points = {{-29, 30}, {-20, 30}, {-20, 28}, {-11, 28}}, color = {162, 29, 33}));
        connect(boolean4Replicator.y, or4_1.u2) annotation(
          Line(points = {{-69, 0}, {-20, 0}, {-20, 12}, {-11, 12}}, color = {162, 29, 33}));
        connect(boolean4Replicator.y, not4_1.u) annotation(
          Line(points = {{-69, 0}, {-60, 0}, {-60, 30}, {-51, 30}}, color = {162, 29, 33}));
        connect(or4_1.y, eval.a) annotation(
          Line(points = {{11, 20}, {20, 20}, {20, 8}, {29, 8}}, color = {162, 29, 33}));
        //         Text(
        //           extent={{-74,32},{74,-36}},
        //           lineColor={0,0,0},
        //           fillColor={28,108,200},
        //           fillPattern=FillPattern.Solid,
        //           textString=boxName),
        annotation(
          Icon(coordinateSystem(preserveAspectRatio = false), graphics = {Rectangle(extent = {{-100, 100}, {100, -100}}, fillColor = {162, 29, 33}, lineThickness = 5, fillPattern = FillPattern.Solid, borderPattern = BorderPattern.Raised, lineColor = {0, 0, 0}), Rectangle(extent = {{-78, 80}, {82, -80}}, lineColor = {175, 175, 175}, fillColor = {255, 255, 255}, fillPattern = FillPattern.Solid), Text(extent = {{-70, 72}, {70, 44}}, lineColor = {28, 108, 200}, textString = "Check"), Text(extent = {{-70, 18}, {70, -10}}, lineColor = {28, 108, 200}, textString = "anytime")}),
          Diagram(coordinateSystem(preserveAspectRatio = false)),
          Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    <html>
<p><b><span style=\"font-family: MS Shell Dlg 2;\">Syntax</span></b> </p>
<blockquote><b>y</b> = <b>CheckAnytime </b>(<b>u</b> = condition, <b>tl</b> = time_period); </blockquote>
<p><b><span style=\"font-family: MS Shell Dlg 2;\">Description</span></b> </p>
<p><span style=\"font-family: MS Shell Dlg 2;\">Each instance of this block creates a requirement that evaluates whether the condition <b>u</b> is satisfied (true) as soon as <b>u</b> becomes true within the time period <b>tl</b> (which can be a continuous or discrete time period). The condition is a <a href=\"modelica://CRML.ETL.Types.Boolean4\">Boolean4</a> that takes its values in the { true, false, undecided, undefined } set.</span></p>
<p><span style=\"font-family: MS Shell Dlg 2;\">To create time locators, refer to the <a href=\"modelica://CRML.ETL.TimeLocators.Periods\">Periods</a> block.</span></p>
<p><span style=\"font-family: MS Shell Dlg 2;\">The value of a requirement is a <a href=\"modelica://CRML.ETL.Types.Boolean4\">Boolean4</a> that can be used as input of another Ensure block. It is therefore possible to express requirements on requirements.</span></p>
<p><span style=\"font-family: MS Shell Dlg 2;\">Requirements can be combined using <a href=\"modelica://CRML.ETL.Types.Boolean4\">Boolean4</a> operators, refer to the <a href=\"modelica://CRML.Blocks.Logical4\">Logical4</a> package.</span></p>
<p>The condition <b>u</b> can be generated by converting Boolean signals to Boolean4 signals with the block <a href=\"modelica://CRML.Blocks.Logical4.BooleanToBoolean4\">BooleanToBoolean4</a>, or by using the output y of another <a href=\"modelica://CRML.ETL.Requirements.Ensure\">Ensure</a>, <a href=\"modelica://CRML.ETL.Requirements.CheckInteger\">CheckInteger</a> or <a href=\"modelica://CRML.ETL.Requirements.CheckReal\">CheckReal</a> block.</p>
<p><br><b><span style=\"font-family: MS Shell Dlg 2;\">Example</span></b> </p>
<p><span style=\"font-family: MS Shell Dlg 2;\">This block is demonstrated with the following <a href=\"modelica://ReqSysPro.Examples.TimeLocators.Continuous.After\">example</a>:</span></p>
</html>"),
    version = "1.0");
end CheckAnytime;
