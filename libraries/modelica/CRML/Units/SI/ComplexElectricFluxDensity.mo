within CRML.Units.SI;

operator record ComplexElectricFluxDensity = Complex(redeclare CRML.Units.SI.ElectricFluxDensity re, redeclare CRML.Units.SI.ElectricFluxDensity im) "Complex electric flux density" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");