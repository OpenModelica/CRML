within typical_requirement;

model PartialVerification
  extends PartialRequirements;
  SystemBehavior system
    annotation (Placement(transformation(extent={{-284,-244},{-444,-84}})));
  Modelica.Blocks.Sources.BooleanExpression operation(y=system.operation)
    annotation (Placement(transformation(extent={{-440,60},{-340,100}})));
  Modelica.Blocks.Sources.BooleanExpression normalDomain(y=system.normalDomain)
    annotation (Placement(transformation(extent={{-440,20},{-340,60}})));
  Modelica.Blocks.Sources.BooleanExpression backupDomain(y=system.backupDomain)
    annotation (Placement(transformation(extent={{-440,-20},{-340,20}})));
equation

  connect(inOperation, operation.y)
    annotation (Line(points={{-250,80},{-335,80}}, color={217,67,180}));
  connect(normalDomain.y, inNormalDomain)
    annotation (Line(points={{-335,40},{-250,40}}, color={255,0,255}));
  connect(backupDomain.y, inBackupDomain)
    annotation (Line(points={{-335,0},{-250,0}}, color={255,0,255}));
  annotation (
        Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
    "),  Icon(coordinateSystem(extent={{-500,-440},{600,120}},
          initialScale=0.1), graphics={
                           Rectangle(extent={{-240,120},{600,-440}},lineColor=
             {28,108,200}),
          Line(
            points={{-80,-120},{0,-220},{180,-2}},
            color={0,127,0},
            smooth=Smooth.None,
            thickness=1)}), Diagram(coordinateSystem(extent={{-500,-440},{600,120}},
          initialScale=0.1), graphics={
        Rectangle(
          extent={{-480,-60},{-260,-320}},
          lineColor={28,108,200},
          fillColor={170,255,213},
          fillPattern=FillPattern.Solid),
        Text(
          extent={{-470,-320},{-338,-290}},
          lineColor={28,108,200},
          textString="Behavioral model"),
        Text(
          extent={{-222,-294},{-64,-314}},
          lineColor={28,108,200},
          textString="Requirements model"),
        Rectangle(
          extent={{-480,120},{-260,-40}},
          lineColor={28,108,200},
          fillColor={255,213,170},
          fillPattern=FillPattern.Solid),
        Text(
          extent={{-512,-34},{-374,-16}},
          lineColor={28,108,200},
          textString="Bindings"),
        Rectangle(
          extent={{-240,120},{600,-320}},
          lineColor={28,108,200})}));
end PartialVerification;
