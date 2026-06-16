import java.util.Scanner;

public class Main {
    public static void main(String[] args) throws Exception {
        System.out.print("$ ");
        Scanner sc = new Scanner(System.in);
        String command = sc.nextLine();
        if(command.startsWith("echo ")){
            System.out.println(command.substring(5));
        }
        while (true) { 
        System.out.print("$ ");
        String command2 = sc.nextLine();
        if(command2.startsWith("echo ")){
            System.out.println(command2.substring(5));
        }
        else if(command2.equals("exit")){
            break;
        }
        else{
            System.out.println(command2 + ": command not found");
        }
        }
    }
}
