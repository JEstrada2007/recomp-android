import tempfile
import unittest
import zipfile
from pathlib import Path
from build_usda_catalog import build, aliases, number

class CatalogTests(unittest.TestCase):
    def test_import(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory)
            archive = path / "fixture.zip"
            with zipfile.ZipFile(archive, "w") as z:
                z.writestr("fixture/food.csv", "fdc_id,description\n1,\"Rice, cooked\"\n2,Incomplete\n3,Egg\n")
                z.writestr("fixture/food_nutrient.csv",
                    "fdc_id,nutrient_id,amount\n1,1008,130\n1,1003,2.7\n1,1005,28\n1,1004,0.3\n"
                    "2,1008,50\n3,1008,155\n3,1003,13\n3,1079,0\n")
            output = path / "foods.tsv"
            self.assertEqual(build([archive], output), 2)
            rows = output.read_text().splitlines()
            self.assertEqual(rows[1].split("\t"), ["1", "Rice, cooked", "arroz cocido", "130", "2.7", "28", "0.3", ""])
            self.assertEqual(rows[2].split("\t")[-1], "0")
    def test_invalid_numbers(self):
        for value in ("nan", "inf", "-1", "", None):
            self.assertIsNone(number(value))
        self.assertEqual(number("0"), 0)
    def test_aliases(self):
        self.assertEqual(aliases("Chicken breast, cooked"), "pollo pechuga cocido")
    def test_empty_fails(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory)
            archive = path / "empty.zip"
            with zipfile.ZipFile(archive, "w") as z:
                z.writestr("food.csv", "fdc_id,description\n1,Rice\n")
                z.writestr("food_nutrient.csv", "fdc_id,nutrient_id,amount\n")
            with self.assertRaises(ValueError):
                build([archive], path / "out.tsv")
            self.assertFalse((path / "out.tsv").exists())
if __name__ == "__main__":
    unittest.main()
