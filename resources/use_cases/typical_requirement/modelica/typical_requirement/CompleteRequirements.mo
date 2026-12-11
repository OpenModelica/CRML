within typical_requirement;

model CompleteRequirements
  extends PartialRequirements;
  parameter Boolean reset=true;
  parameter String dirName = Modelica.Utilities.System.getWorkDirectory() "Répertoire contenant les fichiers de données";
  CRML.Blocks.Logical4.BooleanToBoolean4 booleanToBoolean4_4
    annotation (Placement(transformation(extent={{-184,-324},{-176,-316}})));
  inner CRML.Blocks.Logical.GlobalSeed
                                  globalSeed
    annotation (Placement(transformation(extent={{192,-340},{212,-320}})));
  CRML.Blocks.Logical4.Probability probability_R(
    reset=reset,
    fileName="probatest1.csv",
    dirName=dirName)
    annotation (Placement(transformation(extent={{-114,-380},{-94,-360}})));
  CRML.TimeLocators.Continuous.During during_R
    annotation (Placement(transformation(extent={{104,-340},{124,-320}})));
  CRML.Blocks.Math.Greater4 greater4_R
    annotation (Placement(transformation(extent={{64,-380},{84,-360}})));
  CRML.Blocks.Math.Constant proba_R(k=0.99)
    annotation (Placement(transformation(extent={{24,-400},{44,-380}})));
  CRML.Requirements.CheckAtEnd checkAtEnd_R
    annotation (Placement(transformation(extent={{104,-380},{124,-360}})));
  CRML.Blocks.Logical4.ShowBoolean4 showBoolean4_R
    annotation (Placement(transformation(extent={{164,-380},{204,-360}})));
  Modelica.Blocks.Logical.Not not2_R
    annotation (Placement(transformation(extent={{-184,-354},{-176,-346}})));
  Utilities.BooleanInputI inSystemOperatingLife
    annotation (Placement(transformation(extent={{-260,-330},{-240,-310}})));
equation
  connect(during_R.y, checkAtEnd_R.tl) annotation (Line(
      points={{114,-340},{114,-340},{114,-360}},
      color={0,0,255},
      smooth=Smooth.Bezier));
  connect(checkAtEnd_R.y, showBoolean4_R.u)
    annotation (Line(points={{125,-370},{163,-370}}, color={162,29,33}));
  connect(proba_R.y, greater4_R.u2) annotation (Line(points={{45,-390},{54,-390},
          {54,-378},{63,-378}}, color={0,0,0}));
  connect(greater4_R.y, checkAtEnd_R.u)
    annotation (Line(points={{85,-370},{103,-370}}, color={162,29,33}));
  connect(probability_R.y, greater4_R.u1)
    annotation (Line(points={{-93,-370},{63,-370}}, color={0,0,0}));
  connect(during_R.u, booleanToBoolean4_4.y) annotation (Line(points={{103,-330},
          {-36,-330},{-36,-320},{-175.6,-320}}, color={162,29,33}));
  connect(probability_R.u, showBoolean4_r4.u) annotation (Line(points={{-115,-370},
          {-134,-370},{-134,-340},{580,-340},{580,-30},{479,-30}}, color={162,29,
          33}));
  connect(not2_R.y, probability_R.event) annotation (Line(points={{-175.6,-350},
          {-146,-350},{-146,-378},{-115,-378}}, color={255,0,255}));
  connect(inSystemOperatingLife, booleanToBoolean4_4.u)
    annotation (Line(points={{-250,-320},{-184.4,-320}}, color={217,67,180}));
  connect(not2_R.u, inSystemOperatingLife) annotation (Line(points={{-184.8,
          -350},{-200,-350},{-200,-320},{-250,-320}}, color={255,0,255}));
  annotation (
        Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
    "),
    Diagram(coordinateSystem(extent={{-400,-440},{600,120}},
          initialScale=0.1),
                      graphics={
        Rectangle(extent={{-160,-300},{282,-420}},
                                               lineColor={28,108,200},
          fillColor={255,255,170},
          fillPattern=FillPattern.Solid),
        Text(
          extent={{-122,-410},{202,-408}},
          lineColor={28,108,200},
          textString=
              "R: r1, r2, r3 and r4 should be satisfied with a probability of 99,99%.")}), Icon(
        coordinateSystem(extent={{-400,-440},{600,120}}, initialScale=0.1)));
end CompleteRequirements;
