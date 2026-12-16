within CRML.Units.SI;

operator record ComplexMagnetomotiveForce = Complex(redeclare CRML.Units.SI.MagnetomotiveForce re, redeclare CRML.Units.SI.MagnetomotiveForce im) "Complex magneto motive force" annotation(Documentation(info = "
## Copyright © EDF 2026 - CurrentYear   
## CRML Modelica Library Version 1.0   
    "), version = "1.0");