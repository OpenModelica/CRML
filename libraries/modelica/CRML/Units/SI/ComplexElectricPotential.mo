within CRML.Units.SI;

operator record ComplexElectricPotential = Complex(redeclare CRML.Units.SI.ElectricPotential re, redeclare CRML.Units.SI.ElectricPotential im) "Complex electric potential" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");