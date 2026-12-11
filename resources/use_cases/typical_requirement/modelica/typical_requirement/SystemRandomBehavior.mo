within typical_requirement;

model SystemRandomBehavior
  CRML.Blocks.Logical.BooleanPulse inOperationSource(
    width=20,
    period=21,
    startTime=5)
    annotation (Placement(transformation(extent={{-60,40},{-40,60}})));
  Modelica.Blocks.Sources.BooleanTable inBackupDomainSource(startValue=false,
      table={60,80})
    annotation (Placement(transformation(extent={{-60,-40},{-40,-20}})));
  CRML.ETL.Connectors.BooleanOutput operation
    annotation (Placement(transformation(extent={{100,40},{120,60}})));
  CRML.ETL.Connectors.BooleanOutput backupDomain
    annotation (Placement(transformation(extent={{100,-40},{120,-20}})));
  CRML.ETL.Connectors.BooleanOutput normalDomain
    annotation (Placement(transformation(extent={{100,0},{120,20}})));
  CRML.Blocks.Logical.BooleanPulse inSystemOperatingLifeSource(
    width=100,
    startTime=1,
    period=110)
    annotation (Placement(transformation(extent={{-60,-80},{-40,-60}})));
  CRML.ETL.Connectors.BooleanOutput operatingLife
    annotation (Placement(transformation(extent={{100,-80},{120,-60}})));
  CRML.Blocks.Logical.RandomFailure randomInNormalDomainSource
    annotation (Placement(transformation(extent={{-60,0},{-40,20}})));
  CRML.Blocks.Math.Constant
                       const1(k=0.01)
    annotation (Placement(transformation(extent={{-100,10},{-80,30}})));
  CRML.Blocks.Math.Constant
                       const2(k=3)
    annotation (Placement(transformation(extent={{-100,-20},{-80,0}})));
equation
  connect(inOperationSource.y, operation)
    annotation (Line(points={{-39,50},{110,50}}, color={217,67,180}));
  connect(inBackupDomainSource.y, backupDomain) annotation (Line(points={{-39,-30},
          {-39,-29},{110,-29},{110,-30}},      color={255,0,255}));
  connect(inSystemOperatingLifeSource.y, operatingLife) annotation (Line(
        points={{-39,-70},{32,-70},{32,-70},{110,-70}}, color={217,67,180}));
  connect(const1.y, randomInNormalDomainSource.failureRate) annotation (Line(
        points={{-79,20},{-70,20},{-70,10},{-61,10}}, color={0,0,0}));
  connect(const2.y, randomInNormalDomainSource.repairRate) annotation (Line(
        points={{-79,-10},{-70,-10},{-70,2},{-61,2}}, color={0,0,0}));
  connect(randomInNormalDomainSource.y, normalDomain)
    annotation (Line(points={{-39,10},{110,10}}, color={217,67,180}));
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
end SystemRandomBehavior;
