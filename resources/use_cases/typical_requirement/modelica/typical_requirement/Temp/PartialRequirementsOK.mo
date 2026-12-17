within typical_requirement.Temp;

model PartialRequirementsOK
  CRML.Blocks.Logical.BooleanPulse inOperation(
    width=20,
    period=21,
    startTime=5)
    annotation (Placement(transformation(extent={{-280,70},{-260,90}})));

  CRML.ETL.Types.Boolean4 b;

  parameter Modelica.Units.NonSI.Time_day one_year = 365;

  CRML.Blocks.Logical4.BooleanToBoolean4 booleanToBoolean4_1
    annotation (Placement(transformation(extent={{-184,76},{-176,84}})));
  CRML.Blocks.Logical4.BooleanToBoolean4 booleanToBoolean4_2
    annotation (Placement(transformation(extent={{-184,36},{-176,44}})));
  CRML.Blocks.Logical4.BooleanToBoolean4 booleanToBoolean4_3
    annotation (Placement(transformation(extent={{-184,-4},{-176,4}})));
  CRML.Blocks.Logical4.ShowBoolean4 showBoolean4_r1
    annotation (Placement(transformation(extent={{-82,28},{-42,50}})));
  CRML.TimeLocators.Continuous.During during_r1(rightBoundaryIncluded=false,
      leftBoundaryIncluded=false)
    annotation (Placement(transformation(extent={{-140,70},{-120,90}})));
  CRML.Requirements.Ensure ensure_r1
    annotation (Placement(transformation(extent={{-140,30},{-120,50}})));
  CRML.Requirements.CheckAtEnd checkAtEnd_r2_outside
    annotation (Placement(transformation(extent={{-40,-100},{-20,-80}})));
  CRML.TimeLocators.Continuous.AfterFor
                                during_r2_outside
    annotation (Placement(transformation(extent={{-46,-32},{-26,-12}})));
  Modelica.Blocks.Logical.Not not1
    annotation (Placement(transformation(extent={{-150,-30},{-130,-10}})));
  CRML.Blocks.Logical4.BooleanToBoolean4 booleanToBoolean4_5
    annotation (Placement(transformation(extent={{-114,-24},{-106,-16}})));
  CRML.Blocks.Logical4.bImplies4 implies4_r2a
    annotation (Placement(transformation(extent={{-80,-100},{-60,-80}})));
  CRML.TimeLocators.Continuous.During during_r2
    annotation (Placement(transformation(extent={{82,-58},{102,-38}})));
  CRML.Requirements.Ensure ensure_r2
    annotation (Placement(transformation(extent={{82,-92},{102,-72}})));
  CRML.Blocks.Logical4.bImplies4 implies4_r2b
    annotation (Placement(transformation(extent={{14,-92},{34,-72}})));
  CRML.Blocks.Logical4.bNot4 not_r3
    annotation (Placement(transformation(extent={{-120,-202},{-100,-182}})));
  CRML.ETL.Requirements.CheckInteger count_r3(               redeclare
      model Condition =
        CRML.ETL.Requirements.Conditions.MathInteger.IntegerLowerEqual, redeclare
      model Function =
        CRML.ETL.Requirements.Functions.MathInteger.EventCounter)
    annotation (Placement(transformation(extent={{40,-252},{60,-232}})));
  CRML.ETL.TimeLocators.Periods during_r2_outside1
    annotation (Placement(transformation(extent={{40,-192},{60,-172}})));
  CRML.Blocks.Events.EventDelay eventDelay1
    annotation (Placement(transformation(extent={{-20,-222},{0,-202}})));
  CRML.Blocks.Math.Constant minute(k=60)
    annotation (Placement(transformation(extent={{-60,-232},{-40,-212}})));
  CRML.Blocks.Events.Event4ToEvent event4ToEvent
    annotation (Placement(transformation(extent={{-54,-206},{-46,-198}})));
  CRML.Blocks.Logical4.BooleanToBoolean4 booleanToBoolean4_7
    annotation (Placement(transformation(extent={{16,-206},{24,-198}})));
  CRML.Blocks.Logical4.ShowBoolean4 showBoolean4_r2
    annotation (Placement(transformation(extent={{122,-92},{162,-72}})));
  CRML.Blocks.Logical4.ShowBoolean4 showBoolean4_r2_outside
    annotation (Placement(transformation(extent={{82,-120},{122,-100}})));
  CRML.Blocks.Logical4.ShowBoolean4 showBoolean4_r3
    annotation (Placement(transformation(extent={{82,-252},{122,-232}})));
  CRML.Blocks.Logical4.And4_n and4_n_r4(N=3)
    annotation (Placement(transformation(extent={{220,-40},{240,-20}})));
  CRML.Blocks.Logical4.bNot4 not_r4
    annotation (Placement(transformation(extent={{260,-40},{280,-20}})));
  CRML.Blocks.Logical4.bImplies4 implies4_r4
    annotation (Placement(transformation(extent={{440,-40},{460,-20}})));
  CRML.Requirements.CheckAtEnd checkAtEnd_r4
    annotation (Placement(transformation(extent={{400,-120},{420,-100}})));
  CRML.ETL.TimeLocators.Periods during_r2_outside2
    annotation (Placement(transformation(extent={{400,-70},{420,-50}})));
  CRML.Blocks.Events.EventDelay eventDelay2
    annotation (Placement(transformation(extent={{330,-100},{350,-80}})));
  CRML.Blocks.Math.Constant              delay_r4(k=35)
    annotation (Placement(transformation(extent={{280,-110},{300,-90}})));
  CRML.Blocks.Events.Event4ToEvent event4ToEvent_r4
    annotation (Placement(transformation(extent={{306,-84},{314,-76}})));
  CRML.Blocks.Logical4.BooleanToBoolean4 booleanToBoolean4_r4
    annotation (Placement(transformation(extent={{366,-84},{374,-76}})));
  CRML.Blocks.Logical4.ShowBoolean4 showBoolean4_r4
    annotation (Placement(transformation(extent={{480,-40},{520,-20}})));
  CRML.Blocks.Math.Constant              delay_r2(k=10)
    annotation (Placement(transformation(extent={{-102,-60},{-82,-40}})));
  CRML.Blocks.MathInteger.IntegerConstant threshold_r3(K=2)
    annotation (Placement(transformation(extent={{-22,-266},{-2,-246}})));
  Modelica.Blocks.Sources.BooleanTable inNormalDomain(startValue=false, table={5,
        30,35,50,82})
    annotation (Placement(transformation(extent={{-280,30},{-260,50}})));
  Modelica.Blocks.Sources.BooleanTable inBackupDomain(startValue=false, table={60,
        80})
    annotation (Placement(transformation(extent={{-280,-10},{-260,10}})));
equation
  connect(showBoolean4_r2_outside.u, checkAtEnd_r2_outside.y) annotation (
      Line(points={{81,-110},{70,-110},{70,-96},{10,-96},{10,-90},{-19,-90}},
                                                          color={162,29,33}));
  b =implies4_r2a.y;
  not_r3.u = b;
  connect(during_r1.u, booleanToBoolean4_1.y)
    annotation (Line(points={{-141,80},{-175.6,80}}, color={162,29,33}));
  connect(during_r1.y, ensure_r1.tl)
    annotation (Line(points={{-130,70},{-130,50}}, color={0,0,255}));
  connect(booleanToBoolean4_2.y, ensure_r1.u)
    annotation (Line(points={{-175.6,40},{-141,40}}, color={162,29,33}));
  connect(ensure_r1.y, showBoolean4_r1.u) annotation (Line(points={{-119,40},
          {-108,40},{-108,39},{-83,39}},  color={162,29,33}));
  connect(not1.y, booleanToBoolean4_5.u)
    annotation (Line(points={{-129,-20},{-114.4,-20}}, color={255,0,255}));
  connect(during_r2_outside.y, checkAtEnd_r2_outside.tl)
    annotation (Line(points={{-36,-32},{-36,-56},{-30,-56},{-30,-80}},
                                                   color={0,0,255}));
  connect(implies4_r2a.u1, booleanToBoolean4_1.y) annotation (Line(points={{-81,
          -90},{-170,-90},{-170,80},{-175.6,80}}, color={162,29,33}));
  connect(implies4_r2a.u2, ensure_r1.u) annotation (Line(points={{-81,-98},{
          -166,-98},{-166,40},{-141,40}},
                                     color={162,29,33}));
  connect(implies4_r2a.y, checkAtEnd_r2_outside.u)
    annotation (Line(points={{-59,-90},{-41,-90}}, color={162,29,33}));
  connect(during_r2.u, booleanToBoolean4_1.y) annotation (Line(points={{81,-48},
          {0,-48},{0,14},{-170,14},{-170,80},{-175.6,80}},      color={162,29,
          33}));
  connect(checkAtEnd_r2_outside.y, implies4_r2b.u2)
    annotation (Line(points={{-19,-90},{13,-90}}, color={162,29,33}));
  connect(implies4_r2b.y, ensure_r2.u)
    annotation (Line(points={{35,-82},{81,-82}}, color={162,29,33}));
  connect(not_r3.y, count_r3.u) annotation (Line(points={{-99,-192},{-80,-192},
          {-80,-242},{39,-242}},  color={162,29,33}));
  connect(minute.y, eventDelay1.delay) annotation (Line(points={{-39,-222},{-30,
          -222},{-30,-220},{-21,-220}}, color={0,0,127}));
  connect(not_r3.y, during_r2_outside1.u1) annotation (Line(points={{-99,-192},
          {-80,-192},{-80,-182},{39,-182}},color={162,29,33}));
  connect(event4ToEvent.u,not_r3. y) annotation (Line(points={{-54.4,-202},{
          -60,-202},{-60,-192},{-99,-192}},
                                        color={162,29,33}));
  connect(event4ToEvent.y, eventDelay1.u) annotation (Line(points={{-45.6,
          -202},{-32,-202},{-32,-212},{-21,-212}},
                                             color={217,67,180}));
  connect(eventDelay1.y, booleanToBoolean4_7.u) annotation (Line(points={{1,-212},
          {8,-212},{8,-202},{15.6,-202}}, color={217,67,180}));
  connect(during_r2_outside1.u2, booleanToBoolean4_7.y) annotation (Line(points={{39,-190},
          {32,-190},{32,-202},{24.4,-202}},           color={162,29,33}));
  connect(during_r2_outside1.y, count_r3.tl)
    annotation (Line(points={{50,-192},{50,-232}}, color={0,0,255}));
  connect(during_r2.y, ensure_r2.tl)
    annotation (Line(points={{92,-58},{92,-72},{92,-72}}, color={0,0,255}));
  connect(ensure_r2.y, showBoolean4_r2.u)
    annotation (Line(points={{103,-82},{121,-82}}, color={162,29,33}));
  connect(count_r3.y, showBoolean4_r3.u)
    annotation (Line(points={{61,-242},{81,-242}}, color={162,29,33}));
  connect(and4_n_r4.y, not_r4.u)
    annotation (Line(points={{241,-30},{259,-30}},   color={162,29,33}));
  connect(not_r4.y, implies4_r4.u1)
    annotation (Line(points={{281,-30},{439,-30}},   color={162,29,33}));
  connect(delay_r4.y, eventDelay2.delay) annotation (Line(points={{301,-100},
          {320,-100},{320,-98},{329,-98}}, color={0,0,127}));
  connect(during_r2_outside2.y, checkAtEnd_r4.tl)
    annotation (Line(points={{410,-70},{410,-100}}, color={0,0,255}));
  connect(event4ToEvent_r4.u, not_r4.y) annotation (Line(points={{305.6,-80},
          {292,-80},{292,-30},{281,-30}}, color={162,29,33}));
  connect(event4ToEvent_r4.y, eventDelay2.u) annotation (Line(points={{314.4,
          -80},{320,-80},{320,-90},{329,-90}}, color={217,67,180}));
  connect(during_r2_outside2.u1, not_r4.y) annotation (Line(points={{399,-60},
          {292,-60},{292,-30},{281,-30}}, color={162,29,33}));
  connect(eventDelay2.y, booleanToBoolean4_r4.u) annotation (Line(points={{
          351,-90},{360,-90},{360,-80},{365.6,-80}}, color={217,67,180}));
  connect(booleanToBoolean4_r4.y, during_r2_outside2.u2) annotation (Line(
        points={{374.4,-80},{380,-80},{380,-68},{399,-68}}, color={162,29,33}));
  connect(booleanToBoolean4_3.y, checkAtEnd_r4.u) annotation (Line(points={{-175.6,
          0},{-132,0},{-132,6},{190,6},{190,-110},{399,-110}},
                       color={162,29,33}));
  connect(implies4_r4.u2, checkAtEnd_r4.y) annotation (Line(points={{439,-38},
          {430,-38},{430,-110},{421,-110}}, color={162,29,33}));
  connect(implies4_r4.y, showBoolean4_r4.u)
    annotation (Line(points={{461,-30},{479,-30}}, color={162,29,33}));
  connect(count_r3.threshold, threshold_r3.y) annotation (Line(points={{39,-250},
          {20,-250},{20,-256},{-1,-256}}, color={255,127,0}));
  connect(and4_n_r4.u[1], showBoolean4_r1.u) annotation (Line(points={{219,
          -30.6667},{206,-30.6667},{206,-30},{194,-30},{194,16},{-112,16},{
          -112,39},{-83,39}}, color={162,29,33}));
  connect(and4_n_r4.u[2], ensure_r2.y) annotation (Line(points={{219,-30},{
          112,-30},{112,-82},{103,-82}}, color={162,29,33}));
  connect(and4_n_r4.u[3], count_r3.y) annotation (Line(points={{219,
          -29.3333},{190,-29.3333},{190,-152},{68,-152},{68,-242},{61,-242}},
                                                                    color={
          162,29,33}));
  connect(booleanToBoolean4_1.u, inOperation.y)
    annotation (Line(points={{-184.4,80},{-259,80}}, color={217,67,180}));
  connect(booleanToBoolean4_5.y, during_r2_outside.u) annotation (Line(points=
         {{-105.6,-20},{-74,-20},{-74,-22},{-47,-22}}, color={162,29,33}));
  connect(delay_r2.y, during_r2_outside.duration) annotation (Line(points={{
          -81,-50},{-64,-50},{-64,-30},{-47,-30}}, color={0,0,0}));
  connect(implies4_r2b.u1, during_r2_outside.u) annotation (Line(points={{13,
          -82},{-20,-82},{-20,-6},{-86,-6},{-86,-20},{-74,-20},{-74,-22},{-47,
          -22}}, color={162,29,33}));
  connect(booleanToBoolean4_2.u, inNormalDomain.y)
    annotation (Line(points={{-184.4,40},{-259,40}}, color={217,67,180}));
  connect(not1.u, inNormalDomain.y) annotation (Line(points={{-152,-20},{-240,-20},
          {-240,40},{-259,40}}, color={255,0,255}));
  connect(inBackupDomain.y, booleanToBoolean4_3.u)
    annotation (Line(points={{-259,0},{-184.4,0}}, color={255,0,255}));
  annotation (
        Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
    "),
      Icon(coordinateSystem(preserveAspectRatio=false,
        extent={{-300,-440},{600,120}},
        initialScale=0.1)),                                      Diagram(
        coordinateSystem(preserveAspectRatio=false,
        extent={{-300,-440},{600,120}},
        initialScale=0.1), graphics={
        Rectangle(extent={{-160,100},{40,20}}, lineColor={28,108,200},
          fillColor={255,255,170},
          fillPattern=FillPattern.Solid),
        Text(
          extent={{-74,78},{-8,58}},
          lineColor={28,108,200},
          textString="r1: During operation, the system should 
stay within its normal domain."),
        Rectangle(extent={{-160,0},{180,-140}},lineColor={28,108,200},
          fillColor={255,255,170},
          fillPattern=FillPattern.Solid),
        Rectangle(extent={{-160,-160},{200,-282}},
                                               lineColor={28,108,200},
          fillColor={255,255,170},
          fillPattern=FillPattern.Solid),
        Text(
          extent={{-150,-272},{174,-270}},
          lineColor={28,108,200},
          textString="r3: The system should not go outside its normal domain more than n times per minute."),
        Rectangle(extent={{200,0},{560,-140}}, lineColor={28,108,200},
          fillColor={255,255,170},
          fillPattern=FillPattern.Solid),
        Text(
          extent={{206,-8},{550,-10}},
          lineColor={28,108,200},
          textString=
              "r4: If (r1 and r2 and r3) fail, then the system should go to its backup domain within y minutes as soon as the failure is detected."),
        Text(
          extent={{-94,-118},{-18,-122}},
          lineColor={28,108,200},
          textString="r2: If the system fails to stay within its normal domain,
then it should not stay outside of its normal domain
for more than x minutes."),
        Polygon(
          points={{330,-186},{362,-160},{426,-202},{400,-236},{346,-222},{282,
              -256},{266,-210},{330,-186}},
          lineColor={0,77,43},
          fillColor={0,166,81},
          fillPattern=FillPattern.Solid,
          smooth=Smooth.Bezier,
          lineThickness=0.5),
        Polygon(
          points={{426,-240},{438,-184},{482,-210},{468,-288},{404,-292},{336,
              -240},{426,-240}},
          lineColor={162,29,33},
          smooth=Smooth.Bezier,
          fillColor={251,220,81},
          fillPattern=FillPattern.Solid,
          lineThickness=0.5),
        Line(
          points={{378,-196},{412,-182},{390,-162},{376,-164},{366,-184}},
          color={0,0,0},
          smooth=Smooth.Bezier,
          arrow={Arrow.None,Arrow.Filled},
          thickness=0.5),
        Line(
          points={{400,-186},{442,-186},{456,-222}},
          color={0,0,0},
          thickness=0.5,
          smooth=Smooth.Bezier,
          arrow={Arrow.None,Arrow.Filled},
          pattern=LinePattern.Dash),
        Text(
          extent={{344,-204},{344,-204}},
          lineColor={255,255,255},
          lineThickness=0.5,
          fillColor={128,255,0},
          fillPattern=FillPattern.Solid,
          textString="Normal",
          textStyle={TextStyle.Bold}),
        Text(
          extent={{434,-254},{434,-254}},
          lineColor={255,255,255},
          lineThickness=0.5,
          fillColor={128,255,0},
          fillPattern=FillPattern.Solid,
          textString="Backup",
          textStyle={TextStyle.Bold})}));
end PartialRequirementsOK;
