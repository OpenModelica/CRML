within typical_requirement;

model SystemBehavior
  CRML.Blocks.Logical.BooleanPulse inOperationSource(
    width=20,
    period=21,
    startTime=5)
    annotation (Placement(transformation(extent={{-60,40},{-40,60}})));
  Modelica.Blocks.Sources.BooleanTable inNormalDomainSource(startValue=false,
      table={5,30,35,50,82})
    annotation (Placement(transformation(extent={{-60,0},{-40,20}})));
  Modelica.Blocks.Sources.BooleanTable inBackupDomainSource(startValue=false,
      table={60,80})
    annotation (Placement(transformation(extent={{-60,-40},{-40,-20}})));
  CRML.ETL.Connectors.BooleanOutput operation
    annotation (Placement(transformation(extent={{100,40},{120,60}})));
  CRML.ETL.Connectors.BooleanOutput backupDomain
    annotation (Placement(transformation(extent={{100,-40},{120,-20}})));
  CRML.ETL.Connectors.BooleanOutput normalDomain
    annotation (Placement(transformation(extent={{100,0},{120,20}})));
equation
  connect(inOperationSource.y, operation)
    annotation (Line(points={{-39,50},{110,50}}, color={217,67,180}));
  connect(inNormalDomainSource.y, normalDomain)
    annotation (Line(points={{-39,10},{110,10}}, color={255,0,255}));
  connect(backupDomain, inBackupDomainSource.y)
    annotation (Line(points={{110,-30},{-39,-30}}, color={217,67,180}));
  annotation (
        Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
    "),
      Icon(coordinateSystem(preserveAspectRatio=false), graphics={
        Rectangle(
          extent={{-100,100},{100,-100}},
          lineColor={28,108,200},
          fillColor={255,255,255},
          fillPattern=FillPattern.Solid), Text(
          extent={{-52,24},{52,-6}},
          lineColor={28,108,200},
          textString="%name")}),                                 Diagram(
        coordinateSystem(preserveAspectRatio=false)));
end SystemBehavior;
