within typical_requirement;

model CompleteVerification
  extends CompleteRequirements;
  SystemRandomBehavior random_system
    annotation (Placement(transformation(extent={{-284,-280},{-444,-120}})));
  Modelica.Blocks.Sources.BooleanExpression operation(y=random_system.operation)
    annotation (Placement(transformation(extent={{-440,60},{-340,100}})));
  Modelica.Blocks.Sources.BooleanExpression normalDomain(y=random_system.normalDomain)
    annotation (Placement(transformation(extent={{-440,20},{-340,60}})));
  Modelica.Blocks.Sources.BooleanExpression backupDomain(y=random_system.backupDomain)
    annotation (Placement(transformation(extent={{-440,-20},{-340,20}})));
  Modelica.Blocks.Sources.BooleanExpression operatingLife(y=random_system.operatingLife)
    annotation (Placement(transformation(extent={{-440,-60},{-340,-20}})));
equation

  connect(inOperation, operation.y)
    annotation (Line(points={{-250,80},{-335,80}}, color={217,67,180}));
  connect(normalDomain.y, inNormalDomain)
    annotation (Line(points={{-335,40},{-250,40}}, color={255,0,255}));
  connect(backupDomain.y, inBackupDomain)
    annotation (Line(points={{-335,0},{-250,0}}, color={255,0,255}));
  connect(operatingLife.y, inSystemOperatingLife) annotation (Line(points={{
          -335,-40},{-260,-40},{-260,-320},{-250,-320}}, color={255,0,255}));
  annotation(
          Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
    "),
      experiment(StartTime = 0, StopTime = 110, NumberOfIntervals = 1100),
        Icon(coordinateSystem(extent={{-500,-440},{600,120}},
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
          extent={{-480,-100},{-260,-320}},
          lineColor={28,108,200},
          fillColor={170,255,213},
          fillPattern=FillPattern.Solid),
        Text(
          extent={{-470,-320},{-338,-290}},
          lineColor={28,108,200},
          textString="Behavioral model"),
        Text(
          extent={{330,-352},{536,-396}},
          lineColor={28,108,200},
          textString="Requirements model
with probability criteria"),
        Rectangle(
          extent={{-480,120},{-260,-80}},
          lineColor={28,108,200},
          fillColor={255,213,170},
          fillPattern=FillPattern.Solid),
        Text(
          extent={{-512,-74},{-374,-56}},
          lineColor={28,108,200},
          textString="Bindings"),
        Rectangle(
          extent={{-240,120},{600,-440}},
          lineColor={28,108,200})}));
end CompleteVerification;
