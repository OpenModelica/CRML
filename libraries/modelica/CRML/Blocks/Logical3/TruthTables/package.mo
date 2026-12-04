within CRML.Blocks.Logical3;

package TruthTables
        import CRML.ETL.Types.Boolean3;
        constant Boolean3 and3[3, 3] = [Boolean3.undecided, Boolean3.false3, Boolean3.undecided; Boolean3.false3, Boolean3.false3, Boolean3.false3; Boolean3.undecided, Boolean3.false3, Boolean3.true3];
        constant Boolean3 not3[3] = {Boolean3.undecided, Boolean3.true3, Boolean3.false3};
        annotation(
          Icon(graphics = {Rectangle(lineColor = {200, 200, 200}, fillColor = {248, 248, 248}, fillPattern = FillPattern.HorizontalCylinder, extent = {{-100.0, -100.0}, {100.0, 100.0}}, radius = 25.0), Rectangle(lineColor = {128, 128, 128}, extent = {{-100.0, -100.0}, {100.0, 100.0}}, radius = 25.0), Rectangle(extent = {{-76, -26}, {80, -76}}, lineColor = {95, 95, 95}, fillColor = {235, 235, 235}, fillPattern = FillPattern.Solid), Rectangle(extent = {{-76, 24}, {80, -26}}, lineColor = {95, 95, 95}, fillColor = {235, 235, 235}, fillPattern = FillPattern.Solid), Rectangle(extent = {{-76, 74}, {80, 24}}, lineColor = {95, 95, 95}, fillColor = {235, 235, 235}, fillPattern = FillPattern.Solid), Line(points = {{-28, 74}, {-28, -76}}, color = {95, 95, 95}), Line(points = {{24, 74}, {24, -76}}, color = {95, 95, 95})}),
    Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "),
    version = "1.0");
      end TruthTables;